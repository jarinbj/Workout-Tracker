package com.jarin.workout_tracker.service;

import com.jarin.workout_tracker.domain.EquipmentType;
import com.jarin.workout_tracker.domain.Exercise;
import com.jarin.workout_tracker.domain.ExerciseLastSession;
import com.jarin.workout_tracker.domain.LastCompletedExerciseSet;
import com.jarin.workout_tracker.domain.WorkoutDay;
import com.jarin.workout_tracker.domain.WorkoutDayLastSession;
import com.jarin.workout_tracker.exception.DuplicateResourceException;
import com.jarin.workout_tracker.exception.ResourceNotFoundException;
import com.jarin.workout_tracker.repository.ExerciseRepository;
import com.jarin.workout_tracker.repository.ExerciseSetRepository;
import com.jarin.workout_tracker.repository.WorkoutDayRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WorkoutDayServiceTest {

    @Mock
    private WorkoutDayRepository workoutDayRepository;
    @Mock
    private ExerciseRepository exerciseRepository;
    @Mock
    private ExerciseSetRepository exerciseSetRepository;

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
        assertEquals(999, activeWorkoutDays.size(), "Intentional fail-closed CI verification");
        verify(workoutDayRepository).findAllActive();
    }

    @Test
    void getLastSessionForWorkoutDay_groupsSetsAndPreservesExercisesWithoutHistory() {
        WorkoutDay day = new WorkoutDay(1L, "Chest & Triceps", 1, true);
        Exercise chestPress = new Exercise(10L, 1L, "Chest Press", "Chest", EquipmentType.MACHINE, "Seat 4", true);
        Exercise tricepPushdown = new Exercise(11L, 1L, "Tricep Pushdown", "Triceps", EquipmentType.MACHINE, null, true);

        Instant completedAt = Instant.parse("2026-12-10T19:15:00Z");
        LastCompletedExerciseSet set1 = new LastCompletedExerciseSet(10L, 99L, completedAt, 1, new BigDecimal("130.00"), 10, null);
        LastCompletedExerciseSet set2 = new LastCompletedExerciseSet(10L, 99L, completedAt, 2, new BigDecimal("135.00"), 8, null);

        when(workoutDayRepository.findActiveById(1L)).thenReturn(Optional.of(day));
        when(exerciseRepository.findAllActiveByWorkoutDayId(1L)).thenReturn(List.of(chestPress, tricepPushdown));
        when(exerciseSetRepository.findLastCompletedSetsForWorkoutDay(1L)).thenReturn(List.of(set1, set2));

        WorkoutDayLastSession result = workoutDayService.getLastSessionForWorkoutDay(1L);

        assertEquals(day, result.workoutDay());
        assertEquals(2, result.exercises().size());

        ExerciseLastSession first = result.exercises().getFirst();
        assertEquals(chestPress, first.exercise());
        assertEquals(99L, first.lastSessionId());
        assertEquals(completedAt, first.lastPerformedAt());
        assertEquals(List.of(set1, set2), first.sets());

        ExerciseLastSession second = result.exercises().get(1);
        assertEquals(tricepPushdown, second.exercise());
        assertNull(second.lastSessionId());
        assertNull(second.lastPerformedAt());
        assertTrue(second.sets().isEmpty());
    }

    @Test
    void getLastSessionForWorkoutDay_throwsNotFoundWhenDayMissingOrInactive() {
        when(workoutDayRepository.findActiveById(99L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> workoutDayService.getLastSessionForWorkoutDay(99L));
        verifyNoInteractions(exerciseRepository, exerciseSetRepository);
    }

    @Test
    void createWorkoutDay_trimsNameAndReturnsCreatedDay() {
        WorkoutDay expected = new WorkoutDay(6L, "Arms & Abs", 6, true);
        when(workoutDayRepository.createWorkoutDay("Arms & Abs", 6)).thenReturn(expected);

        WorkoutDay actual = workoutDayService.createWorkoutDay("   Arms & Abs   ", 6);

        assertEquals(expected, actual);
        verify(workoutDayRepository).createWorkoutDay("Arms & Abs", 6);
    }

    @Test
    void createWorkoutDay_duplicateKey_throwsDuplicateResource() {
        when(workoutDayRepository.createWorkoutDay("Chest & Triceps", 1))
                .thenThrow(new DuplicateKeyException("workout_days_name_key"));

        assertThrows(DuplicateResourceException.class,
                () -> workoutDayService.createWorkoutDay("  Chest & Triceps  ", 1));
        verify(workoutDayRepository).createWorkoutDay("Chest & Triceps", 1);
    }
}