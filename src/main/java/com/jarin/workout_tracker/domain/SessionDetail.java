package com.jarin.workout_tracker.domain;

import java.time.Instant;
import java.util.List;

public record SessionDetail(
        Long id,
        Long workoutDayId,
        String workoutDayName,
        SessionStatus status,
        Instant startedAt,
        Instant completedAt,
        String notes,
        List<SessionSetDetail> sets
) {
    public static SessionDetail from(SessionHeader header, List<SessionSetDetail> sets) {
        return new SessionDetail(
                header.id(),
                header.workoutDayId(),
                header.workoutDayName(),
                header.status(),
                header.startedAt(),
                header.completedAt(),
                header.notes(),
                sets
        );
    }
}
