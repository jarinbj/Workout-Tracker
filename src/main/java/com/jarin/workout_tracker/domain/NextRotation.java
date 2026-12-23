package com.jarin.workout_tracker.domain;

public record NextRotation(
        WorkoutSession activeSession,
        WorkoutDayLastSession workoutDayLastSession
) {}