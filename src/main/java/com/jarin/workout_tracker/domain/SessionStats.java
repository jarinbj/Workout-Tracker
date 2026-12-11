package com.jarin.workout_tracker.domain;

import java.math.BigDecimal;

public record SessionStats(
        int totalSets,
        BigDecimal totalVolume
) {
}
