package com.jarin.workout_tracker.api.v1.dto;

import com.jarin.workout_tracker.domain.EquipmentType;
import com.jarin.workout_tracker.domain.SessionSetDetail;

import java.math.BigDecimal;
import java.time.Instant;

public record SessionSetDetailResponse(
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
) {
    public static SessionSetDetailResponse from(SessionSetDetail set) {
        return new SessionSetDetailResponse(
                set.id(),
                set.exerciseId(),
                set.exerciseName(),
                set.muscleGroup(),
                set.equipmentType(),
                set.setNumber(),
                set.weightLbs(),
                set.reps(),
                set.durationSeconds(),
                set.loggedAt()
        );
    }
}
