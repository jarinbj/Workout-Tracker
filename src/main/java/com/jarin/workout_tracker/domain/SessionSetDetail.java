package com.jarin.workout_tracker.domain;

import java.math.BigDecimal;
import java.time.Instant;

public record SessionSetDetail(
        Long id,
        Long exerciseId,
        String exerciseName,
        String muscleGroup,
        EquipmentType equipmentType,
        int setNumber,
        BigDecimal weightLbs,
        Integer reps,
        Integer durationSeconds,
        Instant loggedAt
) {}
