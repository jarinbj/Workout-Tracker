package com.jarin.workout_tracker.api.v1.dto;

import com.jarin.workout_tracker.domain.SessionStatus;
import com.jarin.workout_tracker.domain.SessionSummary;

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
    public static SessionSummaryResponse from(SessionSummary summary) {
        return new SessionSummaryResponse(
                summary.id(),
                summary.workoutDayId(),
                summary.status(),
                summary.startedAt(),
                summary.completedAt(),
                summary.notes(),
                summary.durationSeconds(),
                summary.durationFormatted(),
                summary.totalSets(),
                summary.totalVolume()
        );
    }
}
