package com.jarin.workout_tracker.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record WeeklyVolume(
        LocalDate weekStart,
        Instant windowStart,
        Instant windowEnd,
        int minSets,
        List<MuscleGroupVolume> muscleGroups
) {}
