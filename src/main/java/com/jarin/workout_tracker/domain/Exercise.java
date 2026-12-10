package com.jarin.workout_tracker.domain;

public record Exercise(
        Long id,
        Long  workoutDayId,
        String name,
        String muscleGroup,
        EquipmentType equipmentType,
        String defaultNotes,
        boolean isActive
) {}