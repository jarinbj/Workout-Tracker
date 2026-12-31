package com.jarin.workout_tracker.domain;

import java.math.BigDecimal;
import java.time.Instant;

public record ExerciseHistoryEntry(
        Long sessionId,
        Instant completedAt,
        String workoutDayName,
        int setCount,
        BigDecimal topWeightLbs,
        BigDecimal totalVolumeLbs,
        BigDecimal topWeightDeltaLbs,
        BigDecimal volumeDeltaLbs,
        Integer topDurationSeconds,
        Long totalDurationSeconds,
        Integer topDurationDeltaSeconds
) {}
