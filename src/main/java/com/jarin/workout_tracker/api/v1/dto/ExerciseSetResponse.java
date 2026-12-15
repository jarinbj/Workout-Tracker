package com.jarin.workout_tracker.api.v1.dto;

import com.jarin.workout_tracker.domain.ExerciseSet;
import com.jarin.workout_tracker.domain.LoggedSetResult;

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
        boolean isPersonalRecord,
        BigDecimal estimated1Rm
) {
    public static ExerciseSetResponse from(LoggedSetResult result) {
        ExerciseSet set = result.set();
        return new ExerciseSetResponse(
                set.id(),
                set.sessionId(),
                set.exerciseId(),
                set.setNumber(),
                set.weightLbs(),
                set.reps(),
                set.durationSeconds(),
                set.loggedAt(),
                result.isPersonalRecord(),
                result.calculated1RM()
        );
    }
}
