package com.jarin.workout_tracker.service;

import com.jarin.workout_tracker.api.v1.dto.UpdateExerciseRequest;
import com.jarin.workout_tracker.domain.EquipmentType;
import com.jarin.workout_tracker.domain.Exercise;
import com.jarin.workout_tracker.domain.ExerciseCatalogItem;
import com.jarin.workout_tracker.domain.ExerciseHistory;
import com.jarin.workout_tracker.domain.ExerciseHistoryEntry;
import com.jarin.workout_tracker.domain.WorkoutDay;
import com.jarin.workout_tracker.exception.DuplicateResourceException;
import com.jarin.workout_tracker.exception.InvalidRequestException;
import com.jarin.workout_tracker.exception.ResourceConflictException;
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

    private static final Long USER_ID = 1L;
    private static final Long OTHER_USER_ID = 2L;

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
        when(workoutDayRepository.findByIdForShare(USER_ID, 1L)).thenReturn(Optional.of(activeDay(1L)));
        Exercise expected = new Exercise(10L, 1L, "test", "testing", EquipmentType.BARBELL, "NOTES", true);

        when(exerciseRepository.createExercise(USER_ID, 1L, "test", "testing", EquipmentType.BARBELL, "NOTES"))
                .thenReturn(expected);

        Exercise actual = exerciseService.createExercise(USER_ID, 1L, "    test    ", " testing ", EquipmentType.BARBELL, "NOTES           ");

        assertEquals(expected, actual);
        verify(workoutDayRepository).findByIdForShare(USER_ID, 1L);
        verify(exerciseRepository).createExercise(USER_ID, 1L, "test", "testing", EquipmentType.BARBELL, "NOTES");
    }

    @Test
    void createExercise_blankDefaultNotes_normalizesToNull() {
        when(workoutDayRepository.findByIdForShare(USER_ID, 1L)).thenReturn(Optional.of(activeDay(1L)));
        Exercise expected = new Exercise(11L, 1L, "Bench Press", "Chest", EquipmentType.BARBELL, null, true);

        when(exerciseRepository.createExercise(USER_ID, 1L, "Bench Press", "Chest", EquipmentType.BARBELL, null))
                .thenReturn(expected);

        Exercise actual = exerciseService.createExercise(USER_ID, 1L, "  Bench Press  ", " Chest ", EquipmentType.BARBELL, "    ");

        assertEquals(expected, actual);
        assertNull(actual.defaultNotes());
        verify(workoutDayRepository).findByIdForShare(USER_ID, 1L);
        verify(exerciseRepository).createExercise(USER_ID, 1L, "Bench Press", "Chest", EquipmentType.BARBELL, null);
    }

    @Test
    void missingOrOtherUsersWorkoutDay() {
        when(workoutDayRepository.findByIdForShare(OTHER_USER_ID, 1L)).thenReturn(Optional.empty());

        ResourceNotFoundException ex = assertThrows(
                ResourceNotFoundException.class,
                () -> exerciseService.createExercise(OTHER_USER_ID, 1L, "    test    ", " testing ", EquipmentType.BARBELL, "NOTES           ")
        );

        assertEquals("Workout day not found for id: 1", ex.getMessage());
        verify(workoutDayRepository).findByIdForShare(OTHER_USER_ID, 1L);
        verifyNoInteractions(exerciseRepository);
    }

    @Test
    void createExercise_inactiveWorkoutDay_throwsNotFound() {
        when(workoutDayRepository.findByIdForShare(USER_ID, 5L)).thenReturn(Optional.of(archivedDay(5L)));

        ResourceNotFoundException ex = assertThrows(
                ResourceNotFoundException.class,
                () -> exerciseService.createExercise(USER_ID, 5L, "Plank", "Core", EquipmentType.BODYWEIGHT, null)
        );

        assertEquals("Workout day not found for id: 5", ex.getMessage());
        verify(workoutDayRepository).findByIdForShare(USER_ID, 5L);
        verifyNoInteractions(exerciseRepository);
    }

    @Test
    void createExercise_blankRequiredFieldsOrInvalidArgs_throwsInvalidRequest() {
        assertThrows(InvalidRequestException.class,
                () -> exerciseService.createExercise(USER_ID, 1L, "   ", "Chest", EquipmentType.MACHINE, null));
        assertThrows(InvalidRequestException.class,
                () -> exerciseService.createExercise(USER_ID, 1L, "Chest Press", "  ", EquipmentType.MACHINE, null));
        assertThrows(InvalidRequestException.class,
                () -> exerciseService.createExercise(USER_ID, 0L, "Chest Press", "Chest", EquipmentType.MACHINE, null));
        assertThrows(InvalidRequestException.class,
                () -> exerciseService.createExercise(USER_ID, 1L, "Chest Press", "Chest", null, null));

        verifyNoInteractions(workoutDayRepository, exerciseRepository);
    }

    @Test
    void duplicateExercise() {
        when(workoutDayRepository.findByIdForShare(USER_ID, 1L)).thenReturn(Optional.of(activeDay(1L)));

        when(exerciseRepository.createExercise(USER_ID, 1L, "test", "testing", EquipmentType.BARBELL, "NOTES"))
                .thenThrow(new DuplicateKeyException("duplicate"));

        assertThrows(DuplicateResourceException.class,
                () -> exerciseService.createExercise(USER_ID, 1L, "    test    ", " testing ", EquipmentType.BARBELL, "NOTES           "));

        verify(workoutDayRepository).findByIdForShare(USER_ID, 1L);
        verify(exerciseRepository).createExercise(USER_ID, 1L, "test", "testing", EquipmentType.BARBELL, "NOTES");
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
                null,
                null,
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
                new BigDecimal("1500.00"),
                null,
                null,
                null
        );

        when(exerciseRepository.findActiveById(USER_ID, 1L)).thenReturn(Optional.of(exercise));
        when(exerciseSetRepository.findExerciseHistory(USER_ID, 1L)).thenReturn(List.of(session1, session2));

        ExerciseHistory result = exerciseService.getExerciseHistory(USER_ID, 1L);

        assertEquals(exercise, result.exercise());
        assertEquals(2, result.history().size());
        assertNull(result.history().get(0).topWeightDeltaLbs());
        assertNull(result.history().get(0).volumeDeltaLbs());
        assertNull(result.history().get(0).topDurationSeconds());
        assertNull(result.history().get(0).totalDurationSeconds());
        assertNull(result.history().get(0).topDurationDeltaSeconds());
        assertEquals(new BigDecimal("10.00"), result.history().get(1).topWeightDeltaLbs());
        assertEquals(new BigDecimal("1500.00"), result.history().get(1).volumeDeltaLbs());
        assertNull(result.history().get(1).topDurationSeconds());
        assertNull(result.history().get(1).totalDurationSeconds());
        assertNull(result.history().get(1).topDurationDeltaSeconds());
        assertEquals("Shoulders & Upper Body", result.history().get(1).workoutDayName());
        verify(exerciseRepository).findActiveById(USER_ID, 1L);
        verify(exerciseSetRepository).findExerciseHistory(USER_ID, 1L);
    }

    @Test
    void getExerciseHistory_timedWeightedTimedAndMixedEntries_preservesDurationMetricsAndNullSafety() {
        Exercise plank = new Exercise(30L, 5L, "Plank", "Core", EquipmentType.BODYWEIGHT, "Forearms on mat", true);
        ExerciseHistoryEntry timedBaseline = new ExerciseHistoryEntry(
                20L,
                Instant.parse("2026-12-10T18:00:00Z"),
                "Cardio & Core",
                2,
                null,
                BigDecimal.ZERO,
                null,
                null,
                60,
                115L,
                null
        );
        ExerciseHistoryEntry weightedTimed = new ExerciseHistoryEntry(
                25L,
                Instant.parse("2026-12-14T18:00:00Z"),
                "Chest & Triceps",
                2,
                new BigDecimal("25.00"),
                BigDecimal.ZERO,
                null,
                null,
                75,
                135L,
                15
        );
        ExerciseHistoryEntry mixedRepOnly = new ExerciseHistoryEntry(
                28L,
                Instant.parse("2026-12-18T18:00:00Z"),
                "Cardio & Core",
                3,
                null,
                BigDecimal.ZERO,
                null,
                null,
                null,
                null,
                null
        );

        when(exerciseRepository.findActiveById(USER_ID, 30L)).thenReturn(Optional.of(plank));
        when(exerciseSetRepository.findExerciseHistory(USER_ID, 30L))
                .thenReturn(List.of(timedBaseline, weightedTimed, mixedRepOnly));

        ExerciseHistory result = exerciseService.getExerciseHistory(USER_ID, 30L);

        assertEquals(plank, result.exercise());
        assertEquals(3, result.history().size());

        ExerciseHistoryEntry first = result.history().get(0);
        assertNull(first.topWeightLbs());
        assertEquals(60, first.topDurationSeconds());
        assertEquals(115L, first.totalDurationSeconds());
        assertNull(first.topDurationDeltaSeconds());

        ExerciseHistoryEntry second = result.history().get(1);
        assertEquals(new BigDecimal("25.00"), second.topWeightLbs());
        assertEquals(BigDecimal.ZERO, second.totalVolumeLbs());
        assertNull(second.volumeDeltaLbs());
        assertEquals(75, second.topDurationSeconds());
        assertEquals(135L, second.totalDurationSeconds());
        assertEquals(15, second.topDurationDeltaSeconds());
        assertEquals("Chest & Triceps", second.workoutDayName());

        ExerciseHistoryEntry third = result.history().get(2);
        assertNull(third.volumeDeltaLbs());
        assertNull(third.topDurationSeconds());
        assertNull(third.totalDurationSeconds());
        assertNull(third.topDurationDeltaSeconds());

        verify(exerciseRepository).findActiveById(USER_ID, 30L);
        verify(exerciseSetRepository).findExerciseHistory(USER_ID, 30L);
    }

    @Test
    void getExerciseHistory_returnsEmptyHistoryWhenNoCompletedSessionsExist() {
        Exercise exercise = new Exercise(24L, 5L, "Stair Climber", "Cardio", EquipmentType.CARDIO, "20 mins", true);

        when(exerciseRepository.findActiveById(USER_ID, 24L)).thenReturn(Optional.of(exercise));
        when(exerciseSetRepository.findExerciseHistory(USER_ID, 24L)).thenReturn(List.of());

        ExerciseHistory result = exerciseService.getExerciseHistory(USER_ID, 24L);

        assertEquals(exercise, result.exercise());
        assertTrue(result.history().isEmpty());
        verify(exerciseRepository).findActiveById(USER_ID, 24L);
        verify(exerciseSetRepository).findExerciseHistory(USER_ID, 24L);
    }

    @Test
    void getExerciseHistory_throwsNotFoundWhenExerciseMissingInactiveOrBelongsToOtherUser() {
        when(exerciseRepository.findActiveById(OTHER_USER_ID, 1L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> exerciseService.getExerciseHistory(OTHER_USER_ID, 1L));

        verify(exerciseRepository).findActiveById(OTHER_USER_ID, 1L);
        verifyNoInteractions(exerciseSetRepository);
    }

    @Test
    void listExercises_defaultActiveOnly_returnsOrderedActiveCatalogItems() {
        List<ExerciseCatalogItem> expected = List.of(
                new ExerciseCatalogItem(1L, 1L, "Chest & Triceps", true, "Chest Press Machine", "Chest", EquipmentType.MACHINE, "Seat 4", true),
                new ExerciseCatalogItem(7L, 2L, "Back & Biceps", true, "Lat Pulldown", "Back", EquipmentType.MACHINE, null, true)
        );
        when(exerciseRepository.findAllActiveWithWorkoutDay(USER_ID)).thenReturn(expected);

        List<ExerciseCatalogItem> actual = exerciseService.listExercises(USER_ID, false);

        assertEquals(expected, actual);
        verify(exerciseRepository).findAllActiveWithWorkoutDay(USER_ID);
        verify(exerciseRepository, never()).findAllWithWorkoutDay(any());
    }

    @Test
    void listExercises_includeArchivedTrue_returnsAllUserCatalogItemsWithParentDayStatus() {
        List<ExerciseCatalogItem> expected = List.of(
                new ExerciseCatalogItem(1L, 1L, "Chest & Triceps", true, "Chest Press Machine", "Chest", EquipmentType.MACHINE, "Seat 4", true),
                new ExerciseCatalogItem(2L, 1L, "Chest & Triceps", true, "Pec Deck", "Chest", EquipmentType.MACHINE, null, false),
                new ExerciseCatalogItem(24L, 5L, "Cardio & Core", false, "Stair Climber", "Cardio", EquipmentType.CARDIO, "Level 6", false)
        );
        when(exerciseRepository.findAllWithWorkoutDay(OTHER_USER_ID)).thenReturn(expected);

        List<ExerciseCatalogItem> actual = exerciseService.listExercises(OTHER_USER_ID, true);

        assertEquals(expected, actual);
        verify(exerciseRepository).findAllWithWorkoutDay(OTHER_USER_ID);
        verify(exerciseRepository, never()).findAllActiveWithWorkoutDay(any());
    }

    @Test
    void listExercises_returnsEmptyListWhenNoActiveExercisesExist() {
        when(exerciseRepository.findAllActiveWithWorkoutDay(USER_ID)).thenReturn(List.of());

        List<ExerciseCatalogItem> actual = exerciseService.listExercises(USER_ID, false);

        assertTrue(actual.isEmpty());
        verify(exerciseRepository).findAllActiveWithWorkoutDay(USER_ID);
    }

    @Test
    void updateExercise_partialUpdatePreservesOmittedFieldsAndTrimsValues() {
        Exercise existing = new Exercise(1L, 1L, "Chest Press", "Chest", EquipmentType.MACHINE, "Seat 4", true);
        Exercise updated = new Exercise(1L, 1L, "Seated Chest Press", "Chest", EquipmentType.MACHINE, "Seat 5, pin 2", true);
        UpdateExerciseRequest request = new UpdateExerciseRequest(null, "  Seated Chest Press  ", null, null, "  Seat 5, pin 2  ", null);

        when(exerciseRepository.findByIdForUpdate(USER_ID, 1L)).thenReturn(Optional.of(existing));
        when(exerciseRepository.updateExercise(USER_ID, 1L, 1L, "Seated Chest Press", "Chest", EquipmentType.MACHINE, "Seat 5, pin 2", true))
                .thenReturn(updated);

        Exercise actual = exerciseService.updateExercise(USER_ID, 1L, request);

        assertEquals(updated, actual);
        verifyNoInteractions(workoutDayRepository);
        verify(exerciseRepository).updateExercise(USER_ID, 1L, 1L, "Seated Chest Press", "Chest", EquipmentType.MACHINE, "Seat 5, pin 2", true);
    }

    @Test
    void updateExercise_omittedDefaultNotesPreservesExistingWhileBlankClearsToNull() {
        Exercise existing = new Exercise(1L, 1L, "Chest Press", "Chest", EquipmentType.MACHINE, "Seat 4", true);
        Exercise keptNotes = new Exercise(1L, 1L, "Chest Press", "Upper Chest", EquipmentType.MACHINE, "Seat 4", true);
        Exercise clearedNotes = new Exercise(1L, 1L, "Chest Press", "Chest", EquipmentType.MACHINE, null, true);

        when(exerciseRepository.findByIdForUpdate(USER_ID, 1L)).thenReturn(Optional.of(existing));
        when(exerciseRepository.updateExercise(USER_ID, 1L, 1L, "Chest Press", "Upper Chest", EquipmentType.MACHINE, "Seat 4", true))
                .thenReturn(keptNotes);
        when(exerciseRepository.updateExercise(USER_ID, 1L, 1L, "Chest Press", "Chest", EquipmentType.MACHINE, null, true))
                .thenReturn(clearedNotes);

        Exercise firstResult = exerciseService.updateExercise(
                USER_ID,
                1L,
                new UpdateExerciseRequest(null, null, " Upper Chest ", null, null, null)
        );
        Exercise secondResult = exerciseService.updateExercise(
                USER_ID,
                1L,
                new UpdateExerciseRequest(null, null, null, null, "   ", null)
        );

        assertEquals("Seat 4", firstResult.defaultNotes());
        assertNull(secondResult.defaultNotes());
    }

    @Test
    void updateExercise_emptyPayload_throwsInvalidRequest() {
        UpdateExerciseRequest empty = new UpdateExerciseRequest(null, null, null, null, null, null);

        assertThrows(InvalidRequestException.class, () -> exerciseService.updateExercise(USER_ID, 1L, empty));

        verifyNoInteractions(exerciseRepository, workoutDayRepository);
    }

    @Test
    void updateExercise_nonPositiveWorkoutDayId_throwsInvalidRequestBeforeLocking() {
        UpdateExerciseRequest invalidDay = new UpdateExerciseRequest(0L, null, null, null, null, null);

        assertThrows(InvalidRequestException.class, () -> exerciseService.updateExercise(USER_ID, 1L, invalidDay));

        verifyNoInteractions(exerciseRepository, workoutDayRepository);
    }

    @Test
    void updateExercise_missingOrOtherUsersExercise_throwsNotFound() {
        when(exerciseRepository.findByIdForUpdate(OTHER_USER_ID, 1L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> exerciseService.updateExercise(
                OTHER_USER_ID,
                1L,
                new UpdateExerciseRequest(null, null, null, null, "Pin 3", null)
        ));

        verify(exerciseRepository).findByIdForUpdate(OTHER_USER_ID, 1L);
        verifyNoMoreInteractions(exerciseRepository);
        verifyNoInteractions(workoutDayRepository);
    }

    @Test
    void updateExercise_moveToMissingOrOtherUsersWorkoutDay_throwsNotFound() {
        Exercise existing = new Exercise(1L, 1L, "Chest Press", "Chest", EquipmentType.MACHINE, "Seat 4", true);
        when(exerciseRepository.findByIdForUpdate(USER_ID, 1L)).thenReturn(Optional.of(existing));
        when(workoutDayRepository.findByIdForShare(USER_ID, 99L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> exerciseService.updateExercise(
                USER_ID,
                1L,
                new UpdateExerciseRequest(99L, null, null, null, null, null)
        ));

        verify(workoutDayRepository).findByIdForShare(USER_ID, 99L);
        verify(exerciseRepository, never()).updateExercise(any(), any(), any(), any(), any(), any(), any(), anyBoolean());
    }

    @Test
    void updateExercise_moveToArchivedWorkoutDay_throwsNotFound() {
        Exercise existing = new Exercise(1L, 1L, "Chest Press", "Chest", EquipmentType.MACHINE, "Seat 4", true);
        when(exerciseRepository.findByIdForUpdate(USER_ID, 1L)).thenReturn(Optional.of(existing));
        when(workoutDayRepository.findByIdForShare(USER_ID, 5L)).thenReturn(Optional.of(archivedDay(5L)));

        assertThrows(ResourceNotFoundException.class, () -> exerciseService.updateExercise(
                USER_ID,
                1L,
                new UpdateExerciseRequest(5L, null, null, null, null, null)
        ));

        verify(workoutDayRepository).findByIdForShare(USER_ID, 5L);
        verify(exerciseRepository, never()).updateExercise(any(), any(), any(), any(), any(), any(), any(), anyBoolean());
    }

    @Test
    void updateExercise_unchangedWorkoutDayIdUnderArchivedParentDay_allowsNotesEditAndArchiving() {
        Exercise existing = new Exercise(1L, 5L, "Stair Climber", "Cardio", EquipmentType.CARDIO, "Level 5", true);
        Exercise updatedNotes = new Exercise(1L, 5L, "Stair Climber", "Cardio", EquipmentType.CARDIO, "Level 7", true);
        Exercise archived = new Exercise(1L, 5L, "Stair Climber", "Cardio", EquipmentType.CARDIO, "Level 5", false);

        when(exerciseRepository.findByIdForUpdate(USER_ID, 1L)).thenReturn(Optional.of(existing));
        when(exerciseRepository.updateExercise(USER_ID, 1L, 5L, "Stair Climber", "Cardio", EquipmentType.CARDIO, "Level 7", true))
                .thenReturn(updatedNotes);
        when(exerciseRepository.updateExercise(USER_ID, 1L, 5L, "Stair Climber", "Cardio", EquipmentType.CARDIO, "Level 5", false))
                .thenReturn(archived);

        Exercise notesResult = exerciseService.updateExercise(
                USER_ID,
                1L,
                new UpdateExerciseRequest(5L, null, null, null, "  Level 7  ", null)
        );
        Exercise archiveResult = exerciseService.updateExercise(
                USER_ID,
                1L,
                new UpdateExerciseRequest(5L, null, null, null, null, false)
        );

        assertEquals(updatedNotes, notesResult);
        assertEquals(archived, archiveResult);
        verifyNoInteractions(workoutDayRepository);
    }

    @Test
    void updateExercise_unchangedWorkoutDayIdReactivateUnderArchivedParentDay_throwsResourceConflict() {
        Exercise archived = new Exercise(1L, 5L, "Stair Climber", "Cardio", EquipmentType.CARDIO, null, false);

        when(exerciseRepository.findByIdForUpdate(USER_ID, 1L)).thenReturn(Optional.of(archived));
        when(workoutDayRepository.findByIdForShare(USER_ID, 5L)).thenReturn(Optional.of(archivedDay(5L)));

        assertThrows(ResourceConflictException.class, () -> exerciseService.updateExercise(
                USER_ID,
                1L,
                new UpdateExerciseRequest(5L, null, null, null, null, true)
        ));

        verify(workoutDayRepository).findByIdForShare(USER_ID, 5L);
        verify(exerciseRepository, never()).updateExercise(any(), any(), any(), any(), any(), any(), any(), anyBoolean());
    }

    @Test
    void updateExercise_softArchive_succeedsWithoutCheckingParentDay() {
        Exercise existing = new Exercise(1L, 1L, "Chest Press", "Chest", EquipmentType.MACHINE, "Seat 4", true);
        Exercise archived = new Exercise(1L, 1L, "Chest Press", "Chest", EquipmentType.MACHINE, "Seat 4", false);

        when(exerciseRepository.findByIdForUpdate(USER_ID, 1L)).thenReturn(Optional.of(existing));
        when(exerciseRepository.updateExercise(USER_ID, 1L, 1L, "Chest Press", "Chest", EquipmentType.MACHINE, "Seat 4", false))
                .thenReturn(archived);

        Exercise actual = exerciseService.updateExercise(
                USER_ID,
                1L,
                new UpdateExerciseRequest(null, null, null, null, null, false)
        );

        assertEquals(archived, actual);
        verifyNoInteractions(workoutDayRepository);
    }

    @Test
    void updateExercise_reactivateWhenParentDayActive_locksParentDayAndSucceeds() {
        Exercise archived = new Exercise(1L, 1L, "Chest Press", "Chest", EquipmentType.MACHINE, "Seat 4", false);
        Exercise reactivated = new Exercise(1L, 1L, "Chest Press", "Chest", EquipmentType.MACHINE, "Seat 4", true);

        when(exerciseRepository.findByIdForUpdate(USER_ID, 1L)).thenReturn(Optional.of(archived));
        when(workoutDayRepository.findByIdForShare(USER_ID, 1L)).thenReturn(Optional.of(activeDay(1L)));
        when(exerciseRepository.updateExercise(USER_ID, 1L, 1L, "Chest Press", "Chest", EquipmentType.MACHINE, "Seat 4", true))
                .thenReturn(reactivated);

        Exercise actual = exerciseService.updateExercise(
                USER_ID,
                1L,
                new UpdateExerciseRequest(null, null, null, null, null, true)
        );

        assertEquals(reactivated, actual);
        verify(workoutDayRepository).findByIdForShare(USER_ID, 1L);
    }

    @Test
    void updateExercise_reactivateWhenParentDayArchived_throwsResourceConflict() {
        Exercise archived = new Exercise(1L, 5L, "Stair Climber", "Cardio", EquipmentType.CARDIO, null, false);

        when(exerciseRepository.findByIdForUpdate(USER_ID, 1L)).thenReturn(Optional.of(archived));
        when(workoutDayRepository.findByIdForShare(USER_ID, 5L)).thenReturn(Optional.of(archivedDay(5L)));

        assertThrows(ResourceConflictException.class, () -> exerciseService.updateExercise(
                USER_ID,
                1L,
                new UpdateExerciseRequest(null, null, null, null, null, true)
        ));

        verify(workoutDayRepository).findByIdForShare(USER_ID, 5L);
        verify(exerciseRepository, never()).updateExercise(any(), any(), any(), any(), any(), any(), any(), anyBoolean());
    }

    @Test
    void updateExercise_moveFromArchivedDayAndReactivateInOnePatch_locksTargetDayAndSucceeds() {
        Exercise archived = new Exercise(1L, 5L, "Stair Climber", "Cardio", EquipmentType.CARDIO, null, false);
        Exercise movedAndActive = new Exercise(1L, 2L, "Stair Climber", "Cardio", EquipmentType.CARDIO, null, true);

        when(exerciseRepository.findByIdForUpdate(USER_ID, 1L)).thenReturn(Optional.of(archived));
        when(workoutDayRepository.findByIdForShare(USER_ID, 2L)).thenReturn(Optional.of(activeDay(2L)));
        when(exerciseRepository.updateExercise(USER_ID, 1L, 2L, "Stair Climber", "Cardio", EquipmentType.CARDIO, null, true))
                .thenReturn(movedAndActive);

        Exercise actual = exerciseService.updateExercise(
                USER_ID,
                1L,
                new UpdateExerciseRequest(2L, null, null, null, null, true)
        );

        assertEquals(movedAndActive, actual);
        verify(workoutDayRepository).findByIdForShare(USER_ID, 2L);
    }

    @Test
    void updateExercise_duplicateKey_throwsDuplicateResource() {
        Exercise existing = new Exercise(1L, 1L, "Chest Press", "Chest", EquipmentType.MACHINE, "Seat 4", true);

        when(exerciseRepository.findByIdForUpdate(USER_ID, 1L)).thenReturn(Optional.of(existing));
        when(exerciseRepository.updateExercise(USER_ID, 1L, 1L, "Incline Press", "Chest", EquipmentType.MACHINE, "Seat 4", true))
                .thenThrow(new DuplicateKeyException("exercises_workout_day_id_name_key"));

        assertThrows(DuplicateResourceException.class, () -> exerciseService.updateExercise(
                USER_ID,
                1L,
                new UpdateExerciseRequest(null, "Incline Press", null, null, null, null)
        ));
    }

    private WorkoutDay activeDay(Long id) {
        return new WorkoutDay(id, "Day " + id, id.intValue(), true);
    }

    private WorkoutDay archivedDay(Long id) {
        return new WorkoutDay(id, "Archived Day " + id, id.intValue(), false);
    }
}
