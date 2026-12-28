package com.jarin.workout_tracker.api.v1.dto;

import com.jarin.workout_tracker.domain.EquipmentType;
import com.jarin.workout_tracker.domain.Exercise;
import com.jarin.workout_tracker.domain.ExerciseHistory;

import java.util.List;

public record ExerciseHistoryResponse(
        Long exerciseId,
        String name,
        String muscleGroup,
        EquipmentType equipmentType,
        String defaultNotes,
        List<ExerciseHistoryEntryResponse> history
) {
    public static ExerciseHistoryResponse from(ExerciseHistory exerciseHistory) {
        Exercise exercise = exerciseHistory.exercise();
        List<ExerciseHistoryEntryResponse> entries = exerciseHistory.history().stream()
                .map(ExerciseHistoryEntryResponse::from)
                .toList();
        return new ExerciseHistoryResponse(
                exercise.id(),
                exercise.name(),
                exercise.muscleGroup(),
                exercise.equipmentType(),
                exercise.defaultNotes(),
                entries
        );
    }
}
