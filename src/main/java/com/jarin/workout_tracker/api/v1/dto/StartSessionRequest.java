package com.jarin.workout_tracker.api.v1.dto;

import jakarta.validation.constraints.NotNull;

public record StartSessionRequest(
        @NotNull Long workoutDayId,
        String notes
        ) {
}
