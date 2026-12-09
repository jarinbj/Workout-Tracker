package com.jarin.workout_tracker.service;

import com.jarin.workout_tracker.domain.WorkoutDay;
import com.jarin.workout_tracker.repository.WorkoutDayRepository;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(MockitoExtension.class)
class WorkoutDayServiceTest {
    @Mock
    private WorkoutDayRepository workoutDayRepository;

    @InjectMocks
    private WorkoutDayService workoutDayService;

    @Test
    void getActiveWorkoutDays() {
        List<WorkoutDay> activeWorkoutDays = workoutDayService.getActiveWorkoutDays();
        int order = 1;
        for(WorkoutDay workoutDay : activeWorkoutDays)
        {
            assertTrue(workoutDay.isActive());
            Assertions.assertEquals(order, workoutDay.rotationOrder());

            order++;
        }
    }
}