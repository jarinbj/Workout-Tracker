package com.jarin.workout_tracker.api.v1.dto;

import com.jarin.workout_tracker.domain.User;

import java.time.Instant;

public record UserResponse(
        Long id,
        String name,
        Instant createdAt
) {
    public static UserResponse from(User user) {
        return new UserResponse(user.id(), user.name(), user.createdAt());
    }
}
