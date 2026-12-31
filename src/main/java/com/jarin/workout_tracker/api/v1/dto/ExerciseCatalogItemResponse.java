package com.jarin.workout_tracker.api.v1.dto;

import com.jarin.workout_tracker.domain.EquipmentType;
import com.jarin.workout_tracker.domain.ExerciseCatalogItem;

public record ExerciseCatalogItemResponse(
        Long id,
        Long workoutDayId,
        String workoutDayName,
        boolean workoutDayIsActive,
        String name,
        String muscleGroup,
        EquipmentType equipmentType,
        String defaultNotes,
        boolean isActive
) {
    public static ExerciseCatalogItemResponse from(ExerciseCatalogItem item) {
        return new ExerciseCatalogItemResponse(
                item.id(),
                item.workoutDayId(),
                item.workoutDayName(),
                item.workoutDayIsActive(),
                item.name(),
                item.muscleGroup(),
                item.equipmentType(),
                item.defaultNotes(),
                item.isActive()
        );
    }
}
