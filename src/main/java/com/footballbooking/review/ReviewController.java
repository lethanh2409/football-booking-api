package com.footballbooking.review;

import com.footballbooking.auth.AuthUser;
import com.footballbooking.review.ReviewDtos.ReviewRequest;
import com.footballbooking.review.ReviewDtos.ReviewResponse;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/fields/{fieldId}/reviews")
@RequiredArgsConstructor
public class ReviewController {

    private final ReviewService reviewService;
    private final ReviewSummaryService reviewSummaryService;

    @GetMapping
    public List<ReviewResponse> list(@PathVariable Long fieldId) {
        return reviewService.forField(fieldId);
    }

    @GetMapping("/summary")
    public ReviewSummaryService.ReviewSummary summary(@PathVariable Long fieldId) {
        return reviewSummaryService.summarize(fieldId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ReviewResponse create(@PathVariable Long fieldId, @Valid @RequestBody ReviewRequest request,
                                 @AuthenticationPrincipal AuthUser user) {
        return reviewService.create(fieldId, request, user);
    }
}
