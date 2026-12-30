package com.jarin.workout_tracker.api.v1.dto;

import com.jarin.workout_tracker.domain.EquipmentType;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record UpdateExerciseRequest(
        @Positive
        Long workoutDayId,
        @Size(max = 120)
        @Pattern(regexp = "(?s).*\\S.*", message = "must not be blank")
        String name,
        @Size(max = 60)
        @Pattern(regexp = "(?s).*\\S.*", message = "must not be blank")
        String muscleGroup,
        EquipmentType equipmentType,
        String defaultNotes,
        Boolean isActive
) {
    public boolean hasAnyField() {
        return workoutDayId != null
                || name != null
                || muscleGroup != null
                || equipmentType != null
                || defaultNotes != null
                || isActive != null;
    }
}
