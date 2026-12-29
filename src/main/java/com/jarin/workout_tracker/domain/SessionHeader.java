package com.jarin.workout_tracker.domain;

import java.time.Instant;

public record SessionHeader(
        Long id,
        Long workoutDayId,
        String workoutDayName,
        SessionStatus status,
        Instant startedAt,
        Instant completedAt,
        String notes
) {}
