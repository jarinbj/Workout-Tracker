package com.jarin.workout_tracker.domain;

import java.math.BigDecimal;
import java.time.Instant;

public record ExerciseSet(
        Long id,
        Long sessionId,
        Long exerciseId,
        int setNumber,
        BigDecimal weightLbs,
        Integer reps,
        Integer durationSeconds,
        Instant loggedAt
) {}