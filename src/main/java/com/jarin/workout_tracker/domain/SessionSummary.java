package com.jarin.workout_tracker.domain;

import java.math.BigDecimal;
import java.time.Instant;

public record SessionSummary(
        Long id,
        Long workoutDayId,
        SessionStatus status,
        Instant startedAt,
        Instant completedAt,
        String notes,
        long durationSeconds,
        String durationFormatted,
        int totalSets,
        BigDecimal totalVolume
) {}
