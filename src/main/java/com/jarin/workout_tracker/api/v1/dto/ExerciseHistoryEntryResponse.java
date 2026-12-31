package com.jarin.workout_tracker.api.v1.dto;

import com.jarin.workout_tracker.domain.ExerciseHistoryEntry;

import java.math.BigDecimal;
import java.time.Instant;

public record ExerciseHistoryEntryResponse(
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
) {
    public static ExerciseHistoryEntryResponse from(ExerciseHistoryEntry entry) {
        return new ExerciseHistoryEntryResponse(
                entry.sessionId(),
                entry.completedAt(),
                entry.workoutDayName(),
                entry.setCount(),
                entry.topWeightLbs(),
                entry.totalVolumeLbs(),
                entry.topWeightDeltaLbs(),
                entry.volumeDeltaLbs(),
                entry.topDurationSeconds(),
                entry.totalDurationSeconds(),
                entry.topDurationDeltaSeconds()
        );
    }
}
