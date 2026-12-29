package com.jarin.workout_tracker.service;

import com.jarin.workout_tracker.domain.EquipmentType;
import com.jarin.workout_tracker.domain.Exercise;
import com.jarin.workout_tracker.domain.ExerciseCatalogItem;
import com.jarin.workout_tracker.domain.ExerciseHistory;
import com.jarin.workout_tracker.domain.ExerciseHistoryEntry;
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
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ExerciseServiceTest {
    @Mock
    private ExerciseRepository exerciseRepository;

    @Mock
    private WorkoutDayRepository workoutDayRepository;

    @Mock
    private ExerciseSetRepository exerciseSetRepository;

    @InjectMocks
    private ExerciseService exerciseService;

    @Test
    void validCreation() {
        when(workoutDayRepository.existsActiveById(1L)).thenReturn(true);
        Exercise expected = new Exercise(10L, 1L, "test", "testing", EquipmentType.BARBELL, "NOTES", true);

        when(exerciseRepository.createExercise(1L, "test", "testing", EquipmentType.BARBELL, "NOTES"))
                .thenReturn(expected);

        Exercise actual = exerciseService.createExercise(1L, "    test    ", " testing ", EquipmentType.BARBELL, "NOTES           ");

        assertEquals(expected, actual);
        verify(workoutDayRepository).existsActiveById(1L);
        verify(exerciseRepository).createExercise(1L, "test", "testing", EquipmentType.BARBELL, "NOTES");
    }

    @Test
    void createExercise_blankDefaultNotes_normalizesToNull() {
        when(workoutDayRepository.existsActiveById(1L)).thenReturn(true);
        Exercise expected = new Exercise(11L, 1L, "Bench Press", "Chest", EquipmentType.BARBELL, null, true);

        when(exerciseRepository.createExercise(1L, "Bench Press", "Chest", EquipmentType.BARBELL, null))
                .thenReturn(expected);

        Exercise actual = exerciseService.createExercise(1L, "  Bench Press  ", " Chest ", EquipmentType.BARBELL, "    ");

        assertEquals(expected, actual);
        assertNull(actual.defaultNotes());
        verify(exerciseRepository).createExercise(1L, "Bench Press", "Chest", EquipmentType.BARBELL, null);
    }

    @Test
    void missingOrInactiveWorkoutDay() {
        when(workoutDayRepository.existsActiveById(1L)).thenReturn(false);

        assertThrows(ResourceNotFoundException.class, () -> exerciseService.createExercise(1L, "    test    ", " testing ", EquipmentType.BARBELL, "NOTES           "));


        verify(workoutDayRepository).existsActiveById(1L);
        verifyNoInteractions(exerciseRepository);
    }

    @Test
    void duplicateExercise() {
        when(workoutDayRepository.existsActiveById(1L)).thenReturn(true);

        when(exerciseRepository.createExercise(1L, "test", "testing", EquipmentType.BARBELL, "NOTES"))
                .thenThrow(new DuplicateKeyException("duplicate"));

        assertThrows(DuplicateResourceException.class, () -> exerciseService.createExercise(1L, "    test    ", " testing ", EquipmentType.BARBELL, "NOTES           "));

        verify(workoutDayRepository).existsActiveById(1L);
        verify(exerciseRepository).createExercise(1L, "test", "testing", EquipmentType.BARBELL, "NOTES");
    }

    @Test
    void getExerciseHistory_returnsChronologicalMetricsAndDeltas() {
        Exercise exercise = new Exercise(1L, 1L, "Chest Press Machine", "Chest", EquipmentType.MACHINE, "Seat 4", true);
        ExerciseHistoryEntry session1 = new ExerciseHistoryEntry(
                10L,
                Instant.parse("2026-12-10T18:00:00Z"),
                "Chest & Triceps",
                3,
                new BigDecimal("150.00"),
                new BigDecimal("4500.00"),
                null,
                null
        );
        ExerciseHistoryEntry session2 = new ExerciseHistoryEntry(
                14L,
                Instant.parse("2026-12-17T18:00:00Z"),
                "Shoulders & Upper Body",
                4,
                new BigDecimal("160.00"),
                new BigDecimal("6000.00"),
                new BigDecimal("10.00"),
                new BigDecimal("1500.00")
        );

        when(exerciseRepository.findActiveById(1L)).thenReturn(Optional.of(exercise));
        when(exerciseSetRepository.findExerciseHistory(1L)).thenReturn(List.of(session1, session2));

        ExerciseHistory result = exerciseService.getExerciseHistory(1L);

        assertEquals(exercise, result.exercise());
        assertEquals(2, result.history().size());
        assertNull(result.history().get(0).topWeightDeltaLbs());
        assertNull(result.history().get(0).volumeDeltaLbs());
        assertEquals(new BigDecimal("10.00"), result.history().get(1).topWeightDeltaLbs());
        assertEquals(new BigDecimal("1500.00"), result.history().get(1).volumeDeltaLbs());
        assertEquals("Shoulders & Upper Body", result.history().get(1).workoutDayName());
        verify(exerciseRepository).findActiveById(1L);
        verify(exerciseSetRepository).findExerciseHistory(1L);
    }

    @Test
    void getExerciseHistory_returnsEmptyHistoryWhenNoCompletedSessionsExist() {
        Exercise exercise = new Exercise(24L, 5L, "Stair Climber", "Cardio", EquipmentType.CARDIO, "20 mins", true);

        when(exerciseRepository.findActiveById(24L)).thenReturn(Optional.of(exercise));
        when(exerciseSetRepository.findExerciseHistory(24L)).thenReturn(List.of());

        ExerciseHistory result = exerciseService.getExerciseHistory(24L);

        assertEquals(exercise, result.exercise());
        assertTrue(result.history().isEmpty());
        verify(exerciseRepository).findActiveById(24L);
        verify(exerciseSetRepository).findExerciseHistory(24L);
    }

    @Test
    void getExerciseHistory_throwsNotFoundWhenExerciseMissingOrInactive() {
        when(exerciseRepository.findActiveById(999L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> exerciseService.getExerciseHistory(999L));

        verify(exerciseRepository).findActiveById(999L);
        verifyNoInteractions(exerciseSetRepository);
    }

    @Test
    void listActiveExercises_returnsOrderedCatalogItems() {
        List<ExerciseCatalogItem> expected = List.of(
                new ExerciseCatalogItem(1L, 1L, "Chest & Triceps", "Chest Press Machine", "Chest", EquipmentType.MACHINE, "Seat 4", true),
                new ExerciseCatalogItem(7L, 2L, "Back & Biceps", "Lat Pulldown", "Back", EquipmentType.MACHINE, null, true)
        );
        when(exerciseRepository.findAllActiveWithWorkoutDay()).thenReturn(expected);

        List<ExerciseCatalogItem> actual = exerciseService.listActiveExercises();

        assertEquals(expected, actual);
        verify(exerciseRepository).findAllActiveWithWorkoutDay();
    }

    @Test
    void listActiveExercises_returnsEmptyListWhenNoActiveExercisesExist() {
        when(exerciseRepository.findAllActiveWithWorkoutDay()).thenReturn(List.of());

        List<ExerciseCatalogItem> actual = exerciseService.listActiveExercises();

        assertTrue(actual.isEmpty());
        verify(exerciseRepository).findAllActiveWithWorkoutDay();
    }
}