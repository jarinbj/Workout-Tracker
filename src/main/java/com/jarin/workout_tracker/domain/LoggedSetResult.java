package com.jarin.workout_tracker.domain;

import java.math.BigDecimal;

public record LoggedSetResult(
        ExerciseSet set,
        boolean isPersonalRecord,
        BigDecimal calculated1RM
) {
}
