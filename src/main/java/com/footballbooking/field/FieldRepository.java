package com.footballbooking.field;

import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FieldRepository extends JpaRepository<Field, Long> {

    @Query("""
            SELECT f FROM Field f
            WHERE f.active = true
              AND (:district IS NULL OR LOWER(f.district) = LOWER(CAST(:district AS string)))
              AND (:type IS NULL OR f.fieldType = :type)
            """)
    Page<Field> search(@Param("district") String district, @Param("type") FieldType type, Pageable pageable);

    List<Field> findByOwnerId(Long ownerId);

    @Query("SELECT DISTINCT f.district FROM Field f WHERE f.active = true ORDER BY f.district")
    List<String> findActiveDistricts();
}
