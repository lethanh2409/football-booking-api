package com.footballbooking.booking;

import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BookingRepository extends JpaRepository<Booking, Long> {

    /** Active bookings of a field that overlap [from, to). */
    @Query("""
            SELECT b FROM Booking b
            WHERE b.field.id = :fieldId
              AND b.status <> com.footballbooking.booking.BookingStatus.CANCELLED
              AND b.startTime < :to AND b.endTime > :from
            ORDER BY b.startTime
            """)
    List<Booking> findActiveInRange(@Param("fieldId") Long fieldId,
                                    @Param("from") LocalDateTime from,
                                    @Param("to") LocalDateTime to);

    @Query("""
            SELECT b FROM Booking b JOIN FETCH b.field
            WHERE b.user.id = :userId
            ORDER BY b.startTime DESC
            """)
    List<Booking> findByUserIdWithField(@Param("userId") Long userId);

    @Query("""
            SELECT b FROM Booking b JOIN FETCH b.field f JOIN FETCH b.user
            WHERE f.owner.id = :ownerId
            ORDER BY b.startTime DESC
            """)
    List<Booking> findByFieldOwner(@Param("ownerId") Long ownerId);

    @Query("""
            SELECT COUNT(b) > 0 FROM Booking b
            WHERE b.field.id = :fieldId AND b.user.id = :userId
              AND b.status = com.footballbooking.booking.BookingStatus.CONFIRMED
              AND b.endTime < :now
            """)
    boolean hasPlayed(@Param("fieldId") Long fieldId, @Param("userId") Long userId,
                      @Param("now") LocalDateTime now);
}
