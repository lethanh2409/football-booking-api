package com.footballbooking.chat;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public final class ChatDtos {

    private ChatDtos() {
    }

    public record ChatRequest(Long conversationId, @NotBlank @Size(max = 1000) String message) {
    }

    /**
     * A booking the assistant suggests. The assistant never books by itself: the user
     * must press "Xác nhận" in the UI, which calls the normal POST /api/bookings.
     */
    public record BookingProposal(Long fieldId, String fieldName, String address, LocalDateTime startTime,
                                  int hours, BigDecimal totalPrice) {
    }

    public record ChatResponse(Long conversationId, String reply, List<BookingProposal> proposals) {
    }

    public record MessageResponse(ChatRole role, String content, LocalDateTime createdAt) {

        static MessageResponse from(ChatMessage m) {
            return new MessageResponse(m.getRole(), m.getContent(), m.getCreatedAt());
        }
    }

    public record ConversationResponse(Long conversationId, List<MessageResponse> messages) {
    }
}
