package com.footballbooking.review;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ReviewRepository extends JpaRepository<Review, Long> {

    @Query("SELECT r FROM Review r JOIN FETCH r.user WHERE r.field.id = :fieldId ORDER BY r.createdAt DESC")
    List<Review> findByFieldIdWithUser(@Param("fieldId") Long fieldId);

    boolean existsByFieldIdAndUserId(Long fieldId, Long userId);

    @Query("SELECT AVG(r.rating) AS average, COUNT(r) AS count FROM Review r WHERE r.field.id = :fieldId")
    RatingStats statsForField(@Param("fieldId") Long fieldId);

    interface RatingStats {
        Double getAverage();

        long getCount();
    }
}
