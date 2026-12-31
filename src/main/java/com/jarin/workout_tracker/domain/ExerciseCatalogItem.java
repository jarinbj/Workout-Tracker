package com.jarin.workout_tracker.domain;

public record ExerciseCatalogItem(
        Long id,
        Long workoutDayId,
        String workoutDayName,
        boolean workoutDayIsActive,
        String name,
        String muscleGroup,
        EquipmentType equipmentType,
        String defaultNotes,
        boolean isActive
) {}
