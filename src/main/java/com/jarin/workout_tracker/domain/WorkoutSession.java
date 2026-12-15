package com.jarin.workout_tracker.domain;

import java.time.Instant;

public record WorkoutSession(
        Long id,
        Long workoutDayId,
        SessionStatus status,
        Instant startedAt,
        Instant completedAt,
        String notes
) {}