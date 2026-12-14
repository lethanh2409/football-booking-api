package com.footballbooking.review;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;

public final class ReviewDtos {

    private ReviewDtos() {
    }

    public record ReviewRequest(@Min(1) @Max(5) int rating, @Size(max = 1000) String comment) {
    }

    public record ReviewResponse(Long id, Long userId, String userName, int rating, String comment,
                                 LocalDateTime createdAt) {

        public static ReviewResponse from(Review r) {
            return new ReviewResponse(r.getId(), r.getUser().getId(), r.getUser().getFullName(), r.getRating(),
                    r.getComment(), r.getCreatedAt());
        }
    }
}
