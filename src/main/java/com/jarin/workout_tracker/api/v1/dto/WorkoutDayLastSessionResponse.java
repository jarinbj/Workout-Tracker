package com.jarin.workout_tracker.api.v1.dto;

import java.util.List;

public record WorkoutDayLastSessionResponse(
        WorkoutDayResponse workoutDay, List<ExerciseLastSessionResponse> exercises
) {
}
