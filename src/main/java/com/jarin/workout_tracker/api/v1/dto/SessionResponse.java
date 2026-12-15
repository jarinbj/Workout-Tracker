package com.jarin.workout_tracker.api.v1.dto;

import com.jarin.workout_tracker.domain.SessionStatus;
import com.jarin.workout_tracker.domain.WorkoutSession;

import java.time.Instant;

public record SessionResponse(
        Long id,
        Long workoutDayId,
        SessionStatus status,
        Instant startedAt,
        Instant completedAt,
        String notes
) {
    public static SessionResponse from(WorkoutSession session) {
        return new SessionResponse(session.id(), session.workoutDayId(), session.status(), session.startedAt(), session.completedAt(), session.notes());
    }
}