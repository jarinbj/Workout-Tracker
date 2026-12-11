package com.jarin.workout_tracker.api.v1.dto;

import com.jarin.workout_tracker.domain.SessionStatus;

import java.math.BigDecimal;
import java.time.Instant;

public record SessionSummaryResponse(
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
) {
}
