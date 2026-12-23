package com.jarin.workout_tracker.domain;

import java.util.List;

public record WorkoutDayLastSession(
        WorkoutDay workoutDay,
        List<ExerciseLastSession> exercises
) {}