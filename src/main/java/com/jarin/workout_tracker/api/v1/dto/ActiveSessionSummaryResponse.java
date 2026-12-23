package com.jarin.workout_tracker.api.v1.dto;

import java.time.Instant;

public record ActiveSessionSummaryResponse(
        Long id, Instant startedAt, String notes
) {
}
