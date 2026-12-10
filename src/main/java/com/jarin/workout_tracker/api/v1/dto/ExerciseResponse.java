package com.jarin.workout_tracker.api.v1.dto;

import com.jarin.workout_tracker.domain.EquipmentType;
import com.jarin.workout_tracker.domain.Exercise;

public record ExerciseResponse(
        Long id,
        Long  workoutDayId,
        String name,
        String muscleGroup,
        EquipmentType equipmentType,
        String defaultNotes,
        boolean isActive
) {
    public static ExerciseResponse from(Exercise exercise) {
        return new ExerciseResponse(exercise.id(), exercise.workoutDayId(), exercise.name(), exercise.muscleGroup(), exercise.equipmentType(), exercise.defaultNotes(), exercise.isActive());
    }
}