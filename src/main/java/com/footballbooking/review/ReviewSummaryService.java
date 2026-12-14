package com.footballbooking.review;

import com.footballbooking.common.ServiceUnavailableException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Tóm tắt các đánh giá của một sân bằng AI. Kết quả được nhớ lại (cache) theo số lượng
 * đánh giá, nên chỉ gọi AI lại khi có đánh giá mới.
 */
@Service
@Slf4j
public class ReviewSummaryService {

    static final int MIN_REVIEWS = 2;
    private static final int MAX_REVIEWS_IN_PROMPT = 50;

    private final ChatClient chatClient;
    private final ReviewService reviewService;
    private final boolean configured;
    private final Map<Long, CachedSummary> cache = new ConcurrentHashMap<>();

    public record ReviewSummary(String summary, int reviewCount) {
    }

    private record CachedSummary(int reviewCount, String summary) {
    }

    public ReviewSummaryService(ChatClient.Builder builder, ReviewService reviewService,
                                @Value("${spring.ai.google.genai.api-key:not-set}") String apiKey) {
        this.chatClient = builder.build();
        this.reviewService = reviewService;
        this.configured = !apiKey.isBlank() && !"not-set".equals(apiKey);
    }

    public ReviewSummary summarize(Long fieldId) {
        List<ReviewDtos.ReviewResponse> reviews = reviewService.forField(fieldId);
        if (reviews.size() < MIN_REVIEWS) {
            return new ReviewSummary(null, reviews.size());
        }
        CachedSummary cached = cache.get(fieldId);
        if (cached != null && cached.reviewCount() == reviews.size()) {
            return new ReviewSummary(cached.summary(), reviews.size());
        }
        if (!configured) {
            throw new ServiceUnavailableException("Tính năng tóm tắt chưa được cấu hình (thiếu GEMINI_API_KEY)");
        }
        String reviewText = reviews.stream().limit(MAX_REVIEWS_IN_PROMPT)
                .map(r -> "- %d sao: %s".formatted(r.rating(), r.comment() == null ? "(không có nội dung)" : r.comment()))
                .collect(Collectors.joining("\n"));
        String summary;
        try {
            summary = chatClient.prompt()
                    .system("""
                            Bạn tóm tắt đánh giá sân bóng cho người chơi. Viết tiếng Việt, tối đa 3 câu:
                            điểm được khen nhiều, điểm bị chê nhiều, và nhận xét chung. Chỉ dựa trên đánh giá được cung cấp.
                            """)
                    .user(reviewText)
                    .call()
                    .content();
        } catch (RuntimeException e) {
            log.warn("Gemini summary failed", e);
            throw new ServiceUnavailableException("Chưa tóm tắt được đánh giá, bạn thử lại sau nhé");
        }
        cache.put(fieldId, new CachedSummary(reviews.size(), summary));
        return new ReviewSummary(summary, reviews.size());
    }
}
