package com.jarin.workout_tracker.api.v1.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

import java.math.BigDecimal;

public record LogSetRequest(
        @NotNull Long exerciseId,
        @Positive Integer setNumber,
        @PositiveOrZero BigDecimal weightLbs,
        @Positive Integer reps,
        @Positive Integer durationSeconds
) {
}
