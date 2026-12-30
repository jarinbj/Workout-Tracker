package com.jarin.workout_tracker.api.v1.dto;

import com.jarin.workout_tracker.domain.WeeklyVolume;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record WeeklyVolumeResponse(
        LocalDate weekStart,
        Instant windowStart,
        Instant windowEnd,
        String timeZone,
        int minSets,
        List<MuscleGroupVolumeResponse> muscleGroups
) {
    public static WeeklyVolumeResponse from(WeeklyVolume weeklyVolume) {
        List<MuscleGroupVolumeResponse> groups = weeklyVolume.muscleGroups().stream()
                .map(MuscleGroupVolumeResponse::from)
                .toList();
        return new WeeklyVolumeResponse(
                weeklyVolume.weekStart(),
                weeklyVolume.windowStart(),
                weeklyVolume.windowEnd(),
                weeklyVolume.timeZone(),
                weeklyVolume.minSets(),
                groups
        );
    }
}
