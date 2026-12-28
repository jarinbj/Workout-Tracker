package com.jarin.workout_tracker.api.v1.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record CreateWorkoutDayRequest(
        @NotBlank @Size(max = 100)
        String name,
        @NotNull @Positive
        Integer rotationOrder
) {
}
