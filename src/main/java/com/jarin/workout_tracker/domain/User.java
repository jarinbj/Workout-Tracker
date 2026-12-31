package com.jarin.workout_tracker.domain;

import java.time.Instant;

public record User(
        Long id,
        String name,
        Instant createdAt
) {
}
