package com.jarin.workout_tracker.api.v1.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record ExerciseSetResponse(
        Long id,
        Long sessionId,
        Long exerciseId,
        int setNumber,
        BigDecimal weightLbs,
        Integer reps,
        Integer durationSeconds,
        Instant loggedAt,
        boolean isPersonalRecord
) {
}
