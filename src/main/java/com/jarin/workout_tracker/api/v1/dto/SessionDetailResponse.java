package com.jarin.workout_tracker.api.v1.dto;

import com.jarin.workout_tracker.domain.SessionDetail;
import com.jarin.workout_tracker.domain.SessionStatus;

import java.time.Instant;
import java.util.List;

public record SessionDetailResponse(
        Long id,
        Long workoutDayId,
        String workoutDayName,
        SessionStatus status,
        Instant startedAt,
        Instant completedAt,
        String notes,
        List<SessionSetDetailResponse> sets
) {
    public static SessionDetailResponse from(SessionDetail detail) {
        return new SessionDetailResponse(
                detail.id(),
                detail.workoutDayId(),
                detail.workoutDayName(),
                detail.status(),
                detail.startedAt(),
                detail.completedAt(),
                detail.notes(),
                detail.sets().stream()
                        .map(SessionSetDetailResponse::from)
                        .toList()
        );
    }
}
