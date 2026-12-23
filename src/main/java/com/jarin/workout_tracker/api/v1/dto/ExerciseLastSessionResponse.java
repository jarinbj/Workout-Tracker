package com.jarin.workout_tracker.api.v1.dto;

import com.jarin.workout_tracker.domain.EquipmentType;

import java.time.Instant;
import java.util.List;

public record ExerciseLastSessionResponse(
        Long id, String name, String muscleGroup, EquipmentType equipmentType, String defaultNotes, Long lastSessionId,
        Instant lastPerformedAt, List<LastSessionSetResponse> sets
) {
}
