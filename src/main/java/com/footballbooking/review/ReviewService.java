package com.footballbooking.review;

import com.footballbooking.auth.AuthUser;
import com.footballbooking.booking.BookingRepository;
import com.footballbooking.common.BadRequestException;
import com.footballbooking.common.ConflictException;
import com.footballbooking.field.Field;
import com.footballbooking.field.FieldService;
import com.footballbooking.review.ReviewDtos.ReviewRequest;
import com.footballbooking.review.ReviewDtos.ReviewResponse;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ReviewService {

    private final ReviewRepository reviewRepository;
    private final BookingRepository bookingRepository;
    private final FieldService fieldService;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<ReviewResponse> forField(Long fieldId) {
        fieldService.getEntity(fieldId);
        return reviewRepository.findByFieldIdWithUser(fieldId).stream().map(ReviewResponse::from).toList();
    }

    /** Only players who actually played on the field can review it, once. */
    @Transactional
    public ReviewResponse create(Long fieldId, ReviewRequest request, AuthUser currentUser) {
        Field field = fieldService.getEntity(fieldId);
        if (!bookingRepository.hasPlayed(fieldId, currentUser.id(), LocalDateTime.now(clock))) {
            throw new BadRequestException("Bạn cần đá ở sân này trước khi đánh giá");
        }
        if (reviewRepository.existsByFieldIdAndUserId(fieldId, currentUser.id())) {
            throw new ConflictException("Bạn đã đánh giá sân này rồi");
        }
        Review review = new Review();
        review.setField(field);
        review.setUser(currentUser.user());
        review.setRating((short) request.rating());
        review.setComment(request.comment());
        return ReviewResponse.from(reviewRepository.save(review));
    }
}
