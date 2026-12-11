package com.jarin.workout_tracker.api.v1.dto;

import com.jarin.workout_tracker.domain.EquipmentType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record CreateExerciseRequest(
        @NotNull @Positive
        Long  workoutDayId,
        @NotBlank @Size(max = 120)
        String name,
        @NotBlank @Size(max = 60)
        String muscleGroup,
        @NotNull
        EquipmentType equipmentType,
        String defaultNotes
) {
}