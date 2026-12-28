package com.jarin.workout_tracker.api.v1.dto;

import com.jarin.workout_tracker.domain.EquipmentType;
import com.jarin.workout_tracker.domain.Exercise;
import com.jarin.workout_tracker.domain.ExerciseLastSession;

import java.time.Instant;
import java.util.List;

public record ExerciseLastSessionResponse(
        Long id, String name, String muscleGroup, EquipmentType equipmentType, String defaultNotes, Long lastSessionId,
        Instant lastPerformedAt, List<LastSessionSetResponse> sets
) {
    public static ExerciseLastSessionResponse from(ExerciseLastSession item) {
        Exercise exercise = item.exercise();
        List<LastSessionSetResponse> setResponses = item.sets().stream()
                .map(set -> new LastSessionSetResponse(
                        set.setNumber(),
                        set.weightLbs(),
                        set.reps(),
                        set.durationSeconds()
                ))
                .toList();

        return new ExerciseLastSessionResponse(
                exercise.id(),
                exercise.name(),
                exercise.muscleGroup(),
                exercise.equipmentType(),
                exercise.defaultNotes(),
                item.lastSessionId(),
                item.lastPerformedAt(),
                setResponses
        );
    }
}
