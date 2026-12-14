package com.footballbooking.chat;

import com.footballbooking.auth.AuthUser;
import com.footballbooking.booking.BookingService;
import com.footballbooking.chat.ChatDtos.ChatRequest;
import com.footballbooking.chat.ChatDtos.ChatResponse;
import com.footballbooking.chat.ChatDtos.ConversationResponse;
import com.footballbooking.chat.ChatDtos.MessageResponse;
import com.footballbooking.common.NotFoundException;
import com.footballbooking.common.ServiceUnavailableException;
import com.footballbooking.field.FieldService;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

/**
 * Chatbot đặt sân. Mỗi lượt chat:
 * 1. lấy lịch sử gần nhất của hội thoại,
 * 2. gửi lịch sử + câu mới + danh sách công cụ cho Gemini,
 * 3. Gemini có thể gọi công cụ (tìm sân trống, đề xuất đặt sân) nhiều lần rồi trả lời,
 * 4. lưu câu hỏi và câu trả lời.
 *
 * <p>Không mở transaction trong lúc chờ AI trả lời (có thể vài giây) để không giữ kết nối DB.
 */
@Service
@Slf4j
public class ChatService {

    private static final DateTimeFormatter NOW_FORMAT =
            DateTimeFormatter.ofPattern("EEEE, dd/MM/yyyy HH:mm", Locale.forLanguageTag("vi-VN"));

    private final ChatClient chatClient;
    private final ChatConversationRepository conversationRepository;
    private final ChatMessageRepository messageRepository;
    private final FieldService fieldService;
    private final BookingService bookingService;
    private final Clock clock;
    private final int historySize;
    private final boolean configured;

    public ChatService(ChatClient.Builder chatClientBuilder,
                       ChatConversationRepository conversationRepository,
                       ChatMessageRepository messageRepository,
                       FieldService fieldService,
                       BookingService bookingService,
                       Clock clock,
                       @Value("${app.chat.history-size:20}") int historySize,
                       @Value("${spring.ai.google.genai.api-key:not-set}") String apiKey) {
        this.chatClient = chatClientBuilder.build();
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.fieldService = fieldService;
        this.bookingService = bookingService;
        this.clock = clock;
        this.historySize = historySize;
        this.configured = !apiKey.isBlank() && !"not-set".equals(apiKey);
    }

    public ChatResponse chat(ChatRequest request, AuthUser user) {
        if (!configured) {
            throw new ServiceUnavailableException("Chatbot chưa được cấu hình (thiếu GEMINI_API_KEY)");
        }
        ChatConversation conversation = request.conversationId() == null
                ? newConversation(user)
                : conversationRepository.findByIdAndUserId(request.conversationId(), user.id())
                        .orElseThrow(() -> new NotFoundException("Không tìm thấy hội thoại"));

        List<Message> history = loadHistory(conversation.getId());
        BookingTools tools = new BookingTools(fieldService, bookingService, user, clock);

        String reply;
        try {
            reply = chatClient.prompt()
                    .system(systemPrompt(user))
                    .messages(history)
                    .user(request.message())
                    .tools(tools)
                    .call()
                    .content();
        } catch (RuntimeException e) {
            log.warn("Gemini call failed", e);
            throw new ServiceUnavailableException("Chatbot đang bận, bạn thử lại sau ít phút nhé");
        }
        if (reply == null || reply.isBlank()) {
            reply = "Xin lỗi, mình chưa hiểu ý bạn. Bạn nói rõ hơn được không?";
        }

        messageRepository.save(new ChatMessage(conversation, ChatRole.USER, request.message()));
        messageRepository.save(new ChatMessage(conversation, ChatRole.ASSISTANT, reply));
        return new ChatResponse(conversation.getId(), reply, tools.proposals());
    }

    /** The user's most recent conversation, so the chat window can be reopened. */
    public ConversationResponse latest(AuthUser user) {
        return conversationRepository.findFirstByUserIdOrderByIdDesc(user.id())
                .map(c -> new ConversationResponse(c.getId(),
                        messageRepository.findByConversationIdOrderByIdAsc(c.getId()).stream()
                                .map(MessageResponse::from).toList()))
                .orElse(new ConversationResponse(null, List.of()));
    }

    private ChatConversation newConversation(AuthUser user) {
        ChatConversation c = new ChatConversation();
        c.setUser(user.user());
        return conversationRepository.save(c);
    }

    private List<Message> loadHistory(Long conversationId) {
        List<ChatMessage> latest = new ArrayList<>(
                messageRepository.findLatest(conversationId, PageRequest.of(0, historySize)));
        Collections.reverse(latest);
        return latest.stream()
                .<Message>map(m -> m.getRole() == ChatRole.USER
                        ? new UserMessage(m.getContent())
                        : new AssistantMessage(m.getContent()))
                .toList();
    }

    String systemPrompt(AuthUser user) {
        return """
                Bạn là trợ lý đặt sân bóng đá của web "Đặt Sân Nhanh". Trả lời bằng tiếng Việt, ngắn gọn, thân thiện.
                Bây giờ là %s (giờ Việt Nam). Người dùng tên là %s.
                Các quận đang có sân: %s.
                Loại sân: sân 5 người = FIVE_A_SIDE, sân 7 người = SEVEN_A_SIDE, sân 11 người = ELEVEN_A_SIDE.

                Quy tắc:
                - Luôn dùng công cụ để lấy dữ liệu thật. Không tự bịa tên sân, giá hay giờ trống.
                - Đổi các cách nói như "tối mai", "thứ 7 này", "7h tối" thành ngày yyyy-MM-dd và giờ 0-23 trước khi gọi công cụ.
                - Thiếu ngày hoặc giờ thì hỏi lại. Không nói số giờ thì mặc định 1 giờ.
                - Khi người dùng muốn đặt một sân cụ thể, gọi proposeBooking. Bạn KHÔNG tự đặt được sân:
                  người dùng phải bấm nút Xác nhận hiện bên dưới câu trả lời. Không bao giờ nói là đã đặt xong.
                - Giá viết dạng 300.000đ.
                - Chỉ hỗ trợ việc tìm và đặt sân bóng; câu hỏi khác thì lịch sự từ chối.
                """.formatted(LocalDateTime.now(clock).format(NOW_FORMAT), user.user().getFullName(),
                String.join(", ", fieldService.districts()));
    }
}
