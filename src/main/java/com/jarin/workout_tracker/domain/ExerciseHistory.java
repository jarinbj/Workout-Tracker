package com.jarin.workout_tracker.domain;

import java.util.List;

public record ExerciseHistory(
        Exercise exercise,
        List<ExerciseHistoryEntry> history
) {}
