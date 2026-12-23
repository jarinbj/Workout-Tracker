package com.jarin.workout_tracker.domain;

import java.time.Instant;
import java.util.List;

public record ExerciseLastSession(
        Exercise exercise,
        Long lastSessionId,
        Instant lastPerformedAt,
        List<LastCompletedExerciseSet> sets
) {}