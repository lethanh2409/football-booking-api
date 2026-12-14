package com.footballbooking.field;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public final class FieldDtos {

    private FieldDtos() {
    }

    public record FieldRequest(
            @NotBlank @Size(max = 150) String name,
            @NotBlank @Size(max = 255) String address,
            @NotBlank @Size(max = 100) String district,
            @NotNull FieldType fieldType,
            @NotNull @DecimalMin(value = "1000", message = "Giá tối thiểu 1.000đ") BigDecimal pricePerHour,
            @Min(0) @Max(23) int openHour,
            @Min(1) @Max(24) int closeHour,
            String description) {
    }

    public record FieldResponse(
            Long id, String name, String address, String district, FieldType fieldType,
            BigDecimal pricePerHour, int openHour, int closeHour, String description,
            Long ownerId, String ownerName, Double averageRating, long reviewCount) {
    }

    public record TimeSlot(LocalDateTime start, LocalDateTime end, boolean available) {
    }
}
