package com.jarin.workout_tracker.api.v1.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record StartSessionRequest(
        @NotNull @Positive Long workoutDayId,
        String notes
) {
}
