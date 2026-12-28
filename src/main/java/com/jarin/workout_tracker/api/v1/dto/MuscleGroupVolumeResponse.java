package com.jarin.workout_tracker.api.v1.dto;

import com.jarin.workout_tracker.domain.MuscleGroupVolume;

import java.math.BigDecimal;

public record MuscleGroupVolumeResponse(
        String muscleGroup,
        int totalSets,
        BigDecimal totalVolumeLbs
) {
    public static MuscleGroupVolumeResponse from(MuscleGroupVolume volume) {
        return new MuscleGroupVolumeResponse(
                volume.muscleGroup(),
                volume.totalSets(),
                volume.totalVolumeLbs()
        );
    }
}
