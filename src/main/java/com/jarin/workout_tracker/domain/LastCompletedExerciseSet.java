package com.jarin.workout_tracker.domain;

import java.math.BigDecimal;
import java.time.Instant;

public record LastCompletedExerciseSet(
        Long exerciseId,
        Long sessionId,
        Instant completedAt,
        int setNumber,
        BigDecimal weightLbs,
        Integer reps,
        Integer durationSeconds
) {}