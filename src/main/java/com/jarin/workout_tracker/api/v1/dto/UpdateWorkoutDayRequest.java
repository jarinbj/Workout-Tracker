package com.jarin.workout_tracker.api.v1.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record UpdateWorkoutDayRequest(
        @Size(max = 100)
        @Pattern(regexp = "(?s).*\\S.*", message = "must not be blank")
        String name,
        @Positive
        Integer rotationOrder,
        Boolean isActive
) {
    public boolean hasAnyField() {
        return name != null
                || rotationOrder != null
                || isActive != null;
    }
}
