package com.jarin.workout_tracker.api.v1.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

import java.math.BigDecimal;

public record LogSetRequest(
        @NotNull @Positive Long exerciseId,
        @Positive @Max(1000) Integer setNumber,
        @PositiveOrZero @DecimalMax("9999.99") @Digits(integer = 4, fraction = 2) BigDecimal weightLbs,
        @Positive @Max(10000) Integer reps,
        @Positive @Max(86400) Integer durationSeconds
) {
    public boolean hasRequiredMetric() {
        return reps != null || durationSeconds != null;
    }
}
