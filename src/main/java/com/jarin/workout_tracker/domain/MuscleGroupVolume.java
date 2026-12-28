package com.jarin.workout_tracker.domain;

import java.math.BigDecimal;

public record MuscleGroupVolume(
        String muscleGroup,
        int totalSets,
        BigDecimal totalVolumeLbs
) {}
