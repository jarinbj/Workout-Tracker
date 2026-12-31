package com.jarin.workout_tracker.service;

import com.jarin.workout_tracker.api.v1.dto.UpdateWorkoutDayRequest;
import com.jarin.workout_tracker.domain.EquipmentType;
import com.jarin.workout_tracker.domain.Exercise;
import com.jarin.workout_tracker.domain.ExerciseLastSession;
import com.jarin.workout_tracker.domain.LastCompletedExerciseSet;
import com.jarin.workout_tracker.domain.WorkoutDay;
import com.jarin.workout_tracker.domain.WorkoutDayLastSession;
import com.jarin.workout_tracker.exception.DuplicateResourceException;
import com.jarin.workout_tracker.exception.InvalidRequestException;
import com.jarin.workout_tracker.exception.InvalidSessionStateException;
import com.jarin.workout_tracker.exception.ResourceNotFoundException;
import com.jarin.workout_tracker.repository.ExerciseRepository;
import com.jarin.workout_tracker.repository.ExerciseSetRepository;
import com.jarin.workout_tracker.repository.WorkoutDayRepository;
import com.jarin.workout_tracker.repository.WorkoutSessionRepository;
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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WorkoutDayServiceTest {

    private static final Long USER_ID = 1L;
    private static final Long OTHER_USER_ID = 2L;

    @Mock
    private WorkoutDayRepository workoutDayRepository;
    @Mock
    private ExerciseRepository exerciseRepository;
    @Mock
    private ExerciseSetRepository exerciseSetRepository;
    @Mock
    private WorkoutSessionRepository workoutSessionRepository;

    @InjectMocks
    private WorkoutDayService workoutDayService;

    @Test
    void getWorkoutDays_defaultActiveOnly_queriesFindAllActiveForUser() {
        List<WorkoutDay> expected = List.of(
                new WorkoutDay(1L, "Chest & Triceps", 1, true),
                new WorkoutDay(2L, "Back & Biceps", 2, true),
                new WorkoutDay(3L, "Legs & Lower Body", 3, true)
        );

        when(workoutDayRepository.findAllActive(USER_ID)).thenReturn(expected);
        List<WorkoutDay> activeWorkoutDays = workoutDayService.getWorkoutDays(USER_ID, false);

        assertEquals(expected, activeWorkoutDays);
        verify(workoutDayRepository).findAllActive(USER_ID);
        verify(workoutDayRepository, never()).findAll(any());
    }

    @Test
    void getWorkoutDays_includeArchivedTrue_queriesFindAllForUser() {
        List<WorkoutDay> expected = List.of(
                new WorkoutDay(1L, "Chest & Triceps", 1, true),
                new WorkoutDay(5L, "Cardio & Core", 5, false)
        );

        when(workoutDayRepository.findAll(OTHER_USER_ID)).thenReturn(expected);
        List<WorkoutDay> allWorkoutDays = workoutDayService.getWorkoutDays(OTHER_USER_ID, true);

        assertEquals(expected, allWorkoutDays);
        verify(workoutDayRepository).findAll(OTHER_USER_ID);
        verify(workoutDayRepository, never()).findAllActive(any());
    }

    @Test
    void getLastSessionForWorkoutDay_groupsSetsAndPreservesExercisesWithoutHistory() {
        WorkoutDay day = new WorkoutDay(1L, "Chest & Triceps", 1, true);
        Exercise chestPress = new Exercise(10L, 1L, "Chest Press", "Chest", EquipmentType.MACHINE, "Seat 4", true);
        Exercise tricepPushdown = new Exercise(11L, 1L, "Tricep Pushdown", "Triceps", EquipmentType.MACHINE, null, true);

        Instant completedAt = Instant.parse("2026-12-10T19:15:00Z");
        LastCompletedExerciseSet set1 = new LastCompletedExerciseSet(10L, 99L, completedAt, 1, new BigDecimal("130.00"), 10, null);
        LastCompletedExerciseSet set2 = new LastCompletedExerciseSet(10L, 99L, completedAt, 2, new BigDecimal("135.00"), 8, null);

        when(workoutDayRepository.findActiveById(USER_ID, 1L)).thenReturn(Optional.of(day));
        when(exerciseRepository.findAllActiveByWorkoutDayId(USER_ID, 1L)).thenReturn(List.of(chestPress, tricepPushdown));
        when(exerciseSetRepository.findLastCompletedSetsForWorkoutDay(USER_ID, 1L)).thenReturn(List.of(set1, set2));

        WorkoutDayLastSession result = workoutDayService.getLastSessionForWorkoutDay(USER_ID, 1L);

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
    void getLastSessionForWorkoutDay_throwsNotFoundWhenDayMissingInactiveOrBelongsToOtherUser() {
        when(workoutDayRepository.findActiveById(OTHER_USER_ID, 1L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> workoutDayService.getLastSessionForWorkoutDay(OTHER_USER_ID, 1L));
        verifyNoInteractions(exerciseRepository, exerciseSetRepository);
    }

    @Test
    void createWorkoutDay_trimsNameAndReturnsCreatedDay() {
        WorkoutDay expected = new WorkoutDay(6L, "Arms & Abs", 6, true);
        when(workoutDayRepository.createWorkoutDay(USER_ID, "Arms & Abs", 6)).thenReturn(expected);

        WorkoutDay actual = workoutDayService.createWorkoutDay(USER_ID, "   Arms & Abs   ", 6);

        assertEquals(expected, actual);
        verify(workoutDayRepository).createWorkoutDay(USER_ID, "Arms & Abs", 6);
    }

    @Test
    void createWorkoutDay_duplicateKey_throwsDuplicateResource() {
        when(workoutDayRepository.createWorkoutDay(USER_ID, "Chest & Triceps", 1))
                .thenThrow(new DuplicateKeyException("workout_days_user_id_name_key"));

        assertThrows(DuplicateResourceException.class,
                () -> workoutDayService.createWorkoutDay(USER_ID, "  Chest & Triceps  ", 1));
        verify(workoutDayRepository).createWorkoutDay(USER_ID, "Chest & Triceps", 1);
    }

    @Test
    void createWorkoutDay_blankNameOrNonPositiveOrder_throwsInvalidRequest() {
        assertThrows(InvalidRequestException.class, () -> workoutDayService.createWorkoutDay(USER_ID, "   ", 1));
        assertThrows(InvalidRequestException.class, () -> workoutDayService.createWorkoutDay(USER_ID, null, 1));
        assertThrows(InvalidRequestException.class, () -> workoutDayService.createWorkoutDay(USER_ID, "Push", 0));

        verifyNoInteractions(workoutDayRepository);
    }

    @Test
    void updateWorkoutDay_partialUpdateTrimsNameAndPreservesOtherFields() {
        WorkoutDay existing = new WorkoutDay(1L, "Chest & Triceps", 1, true);
        WorkoutDay updated = new WorkoutDay(1L, "Push Day", 1, true);

        when(workoutDayRepository.findByIdForUpdate(USER_ID, 1L)).thenReturn(Optional.of(existing));
        when(workoutDayRepository.updateWorkoutDay(USER_ID, 1L, "Push Day", 1, true)).thenReturn(updated);

        WorkoutDay actual = workoutDayService.updateWorkoutDay(
                USER_ID,
                1L,
                new UpdateWorkoutDayRequest("  Push Day  ", null, null)
        );

        assertEquals(updated, actual);
        verifyNoInteractions(workoutSessionRepository);
    }

    @Test
    void updateWorkoutDay_emptyPayload_throwsInvalidRequest() {
        assertThrows(InvalidRequestException.class, () -> workoutDayService.updateWorkoutDay(
                USER_ID,
                1L,
                new UpdateWorkoutDayRequest(null, null, null)
        ));

        verifyNoInteractions(workoutDayRepository, workoutSessionRepository);
    }

    @Test
    void updateWorkoutDay_missingOrOtherUsersWorkoutDay_throwsNotFound() {
        when(workoutDayRepository.findByIdForUpdate(OTHER_USER_ID, 1L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> workoutDayService.updateWorkoutDay(
                OTHER_USER_ID,
                1L,
                new UpdateWorkoutDayRequest("Legs", null, null)
        ));

        verify(workoutDayRepository).findByIdForUpdate(OTHER_USER_ID, 1L);
        verifyNoInteractions(workoutSessionRepository);
    }

    @Test
    void updateWorkoutDay_softArchiveWithoutActiveSession_succeeds() {
        WorkoutDay existing = new WorkoutDay(5L, "Cardio & Core", 5, true);
        WorkoutDay archived = new WorkoutDay(5L, "Cardio & Core", 5, false);

        when(workoutDayRepository.findByIdForUpdate(USER_ID, 5L)).thenReturn(Optional.of(existing));
        when(workoutSessionRepository.existsActiveSessionForWorkoutDay(USER_ID, 5L)).thenReturn(false);
        when(workoutDayRepository.updateWorkoutDay(USER_ID, 5L, "Cardio & Core", 5, false)).thenReturn(archived);

        WorkoutDay actual = workoutDayService.updateWorkoutDay(
                USER_ID,
                5L,
                new UpdateWorkoutDayRequest(null, null, false)
        );

        assertFalse(actual.isActive());
        verify(workoutSessionRepository).existsActiveSessionForWorkoutDay(USER_ID, 5L);
    }

    @Test
    void updateWorkoutDay_softArchiveWithActiveSession_throwsInvalidSessionState() {
        WorkoutDay existing = new WorkoutDay(1L, "Chest & Triceps", 1, true);

        when(workoutDayRepository.findByIdForUpdate(USER_ID, 1L)).thenReturn(Optional.of(existing));
        when(workoutSessionRepository.existsActiveSessionForWorkoutDay(USER_ID, 1L)).thenReturn(true);

        assertThrows(InvalidSessionStateException.class, () -> workoutDayService.updateWorkoutDay(
                USER_ID,
                1L,
                new UpdateWorkoutDayRequest(null, null, false)
        ));

        verify(workoutSessionRepository).existsActiveSessionForWorkoutDay(USER_ID, 1L);
        verify(workoutDayRepository, never()).updateWorkoutDay(any(), any(), any(), anyInt(), anyBoolean());
    }

    @Test
    void updateWorkoutDay_reactivateAndChangeRotationOrder_succeeds() {
        WorkoutDay archived = new WorkoutDay(5L, "Cardio & Core", 5, false);
        WorkoutDay reactivated = new WorkoutDay(5L, "Cardio & Core", 6, true);

        when(workoutDayRepository.findByIdForUpdate(USER_ID, 5L)).thenReturn(Optional.of(archived));
        when(workoutDayRepository.updateWorkoutDay(USER_ID, 5L, "Cardio & Core", 6, true)).thenReturn(reactivated);

        WorkoutDay actual = workoutDayService.updateWorkoutDay(
                USER_ID,
                5L,
                new UpdateWorkoutDayRequest(null, 6, true)
        );

        assertTrue(actual.isActive());
        assertEquals(6, actual.rotationOrder());
        verifyNoInteractions(workoutSessionRepository);
    }

    @Test
    void updateWorkoutDay_duplicateKey_throwsDuplicateResource() {
        WorkoutDay existing = new WorkoutDay(2L, "Back & Biceps", 2, true);

        when(workoutDayRepository.findByIdForUpdate(USER_ID, 2L)).thenReturn(Optional.of(existing));
        when(workoutDayRepository.updateWorkoutDay(USER_ID, 2L, "Back & Biceps", 1, true))
                .thenThrow(new DuplicateKeyException("workout_days_user_id_rotation_order_key"));

        assertThrows(DuplicateResourceException.class, () -> workoutDayService.updateWorkoutDay(
                USER_ID,
                2L,
                new UpdateWorkoutDayRequest(null, 1, null)
        ));
    }
}
