// api/v1/dto/WorkoutDayResponse.java
package com.jarin.workout_tracker.api.v1.dto;

import com.jarin.workout_tracker.domain.WorkoutDay;

public record WorkoutDayResponse(
        Long id,
        String name,
        int rotationOrder,
        boolean isActive
) {
    public static WorkoutDayResponse from(WorkoutDay day) {
        return new WorkoutDayResponse(day.id(), day.name(), day.rotationOrder(), day.isActive());
    }
}