package com.jarin.workout_tracker.domain;

public record WorkoutDay(
        Long id,
        String name,
        int rotationOrder,
        boolean isActive
) {}