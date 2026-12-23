package com.jarin.workout_tracker.api.v1.dto;

import java.math.BigDecimal;

public record LastSessionSetResponse(
        int setNumber, BigDecimal weightLbs, Integer reps, Integer durationSeconds
) {
}
