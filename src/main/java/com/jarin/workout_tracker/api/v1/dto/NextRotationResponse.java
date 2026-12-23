package com.jarin.workout_tracker.api.v1.dto;

import java.util.List;

public record NextRotationResponse(
        ActiveSessionSummaryResponse activeSession, WorkoutDayResponse workoutDay,
        List<ExerciseLastSessionResponse> exercises
) {
}
