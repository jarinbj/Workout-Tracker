package com.jarin.workout_tracker.service;

import com.jarin.workout_tracker.domain.WorkoutDay;
import com.jarin.workout_tracker.repository.WorkoutDayRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WorkoutDayServiceTest {
    @Mock
    private WorkoutDayRepository workoutDayRepository;

    @InjectMocks
    private WorkoutDayService workoutDayService;

    @Test
    void getActiveWorkoutDays() {
        List<WorkoutDay> expected = List.of(
                new WorkoutDay(1L, "Chest & Triceps", 1, true),
                new WorkoutDay(2L, "Back & Biceps", 2, true),
                new WorkoutDay(3L, "Legs & Lower Body", 3, true)
        );

        when(workoutDayRepository.findAllActive()).thenReturn(expected);
        List<WorkoutDay> activeWorkoutDays = workoutDayService.getActiveWorkoutDays();

        assertEquals(expected, activeWorkoutDays);
        verify(workoutDayRepository).findAllActive();
    }
}