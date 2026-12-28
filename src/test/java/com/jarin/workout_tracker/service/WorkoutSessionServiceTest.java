package com.jarin.workout_tracker.service;

import com.jarin.workout_tracker.api.v1.dto.AbandonSessionRequest;
import com.jarin.workout_tracker.api.v1.dto.CompleteSessionRequest;
import com.jarin.workout_tracker.api.v1.dto.LogSetRequest;
import com.jarin.workout_tracker.api.v1.dto.StartSessionRequest;
import com.jarin.workout_tracker.domain.ExerciseSet;
import com.jarin.workout_tracker.domain.LoggedSetResult;
import com.jarin.workout_tracker.domain.SessionStats;
import com.jarin.workout_tracker.domain.SessionStatus;
import com.jarin.workout_tracker.domain.SessionSummary;
import com.jarin.workout_tracker.domain.WorkoutSession;
import com.jarin.workout_tracker.exception.DuplicateResourceException;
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
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WorkoutSessionServiceTest {

    @Mock
    private WorkoutDayRepository workoutDayRepository;

    @Mock
    private ExerciseRepository exerciseRepository;

    @Mock
    private WorkoutSessionRepository workoutSessionRepository;

    @Mock
    private ExerciseSetRepository exerciseSetRepository;

    @InjectMocks
    private WorkoutSessionService workoutSessionService;

    private static final Instant START_TIME = Instant.parse("2026-12-15T10:00:00Z");
    private static final Instant COMPLETE_TIME = Instant.parse("2026-12-15T10:47:12Z");

    // --- startSession ---

    @Test
    void startSession_validActiveDay_trimsNotesAndReturnsSession() {
        StartSessionRequest request = new StartSessionRequest(1L, "  Feeling strong  ");
        WorkoutSession expected = new WorkoutSession(
                10L, 1L, SessionStatus.IN_PROGRESS, START_TIME, null, "Feeling strong"
        );

        when(workoutDayRepository.existsActiveById(1L)).thenReturn(true);
        when(workoutSessionRepository.createSession(1L, "Feeling strong")).thenReturn(expected);

        WorkoutSession result = workoutSessionService.startSession(request);

        assertEquals(expected, result);
        verify(workoutSessionRepository).createSession(1L, "Feeling strong");
    }

    @Test
    void startSession_blankNotes_normalizesToNull() {
        StartSessionRequest request = new StartSessionRequest(1L, "   ");
        WorkoutSession expected = new WorkoutSession(
                10L, 1L, SessionStatus.IN_PROGRESS, START_TIME, null, null
        );

        when(workoutDayRepository.existsActiveById(1L)).thenReturn(true);
        when(workoutSessionRepository.createSession(1L, null)).thenReturn(expected);

        WorkoutSession result = workoutSessionService.startSession(request);

        assertNull(result.notes());
        verify(workoutSessionRepository).createSession(1L, null);
    }

    @Test
    void startSession_missingOrInactiveDay_throwsResourceNotFound() {
        StartSessionRequest request = new StartSessionRequest(99L, null);
        when(workoutDayRepository.existsActiveById(99L)).thenReturn(false);

        assertThrows(ResourceNotFoundException.class, () -> workoutSessionService.startSession(request));
        verify(workoutSessionRepository, never()).createSession(anyLong(), any());
    }

    @Test
    void startSession_activeSessionExists_throwsInvalidSessionState() {
        StartSessionRequest request = new StartSessionRequest(1L, null);
        when(workoutDayRepository.existsActiveById(1L)).thenReturn(true);
        when(workoutSessionRepository.createSession(1L, null))
                .thenThrow(new DuplicateKeyException("idx_one_active_session"));

        assertThrows(InvalidSessionStateException.class, () -> workoutSessionService.startSession(request));
    }

    // --- logSet ---

    @Test
    void logSet_omittedSetNumber_autoIncrementsAndFlagsPrTrue() {
        WorkoutSession activeSession = activeSession(10L, 1L);
        LogSetRequest request = new LogSetRequest(5L, null, new BigDecimal("105.00"), 10, null);
        ExerciseSet savedSet = new ExerciseSet(
                100L, 10L, 5L, 2, new BigDecimal("105.00"), 10, null, START_TIME
        );

        when(workoutSessionRepository.findById(10L)).thenReturn(Optional.of(activeSession));
        when(exerciseRepository.existsActiveById(5L)).thenReturn(true);
        when(exerciseSetRepository.findNextSetNumber(10L, 5L)).thenReturn(2);
        when(exerciseSetRepository.findRunningPrE1rm(5L)).thenReturn(Optional.of(new BigDecimal("133.33")));
        when(exerciseSetRepository.createSet(10L, 5L, 2, new BigDecimal("105.00"), 10, null))
                .thenReturn(savedSet);

        LoggedSetResult result = workoutSessionService.logSet(10L, request);

        assertEquals(savedSet, result.set());
        assertTrue(result.isPersonalRecord());
        assertEquals(new BigDecimal("140.00"), result.calculated1RM());
        verify(exerciseSetRepository).findNextSetNumber(10L, 5L);
    }

    @Test
    void logSet_explicitSetNumber_skipsAutoIncrementAndTieIsNotPr() {
        WorkoutSession activeSession = activeSession(10L, 1L);
        LogSetRequest request = new LogSetRequest(5L, 3, new BigDecimal("100.00"), 10, null);
        ExerciseSet savedSet = new ExerciseSet(
                101L, 10L, 5L, 3, new BigDecimal("100.00"), 10, null, START_TIME
        );

        when(workoutSessionRepository.findById(10L)).thenReturn(Optional.of(activeSession));
        when(exerciseRepository.existsActiveById(5L)).thenReturn(true);
        when(exerciseSetRepository.findRunningPrE1rm(5L)).thenReturn(Optional.of(new BigDecimal("133.33")));
        when(exerciseSetRepository.createSet(10L, 5L, 3, new BigDecimal("100.00"), 10, null))
                .thenReturn(savedSet);

        LoggedSetResult result = workoutSessionService.logSet(10L, request);

        assertFalse(result.isPersonalRecord());
        assertEquals(new BigDecimal("133.33"), result.calculated1RM());
        verify(exerciseSetRepository, never()).findNextSetNumber(anyLong(), anyLong());
    }

    @Test
    void logSet_noPriorCompletedBaseline_prIsFalse() {
        WorkoutSession activeSession = activeSession(10L, 1L);
        LogSetRequest request = new LogSetRequest(5L, 1, new BigDecimal("200.00"), 1, null);
        ExerciseSet savedSet = new ExerciseSet(
                102L, 10L, 5L, 1, new BigDecimal("200.00"), 1, null, START_TIME
        );

        when(workoutSessionRepository.findById(10L)).thenReturn(Optional.of(activeSession));
        when(exerciseRepository.existsActiveById(5L)).thenReturn(true);
        when(exerciseSetRepository.findRunningPrE1rm(5L)).thenReturn(Optional.empty());
        when(exerciseSetRepository.createSet(10L, 5L, 1, new BigDecimal("200.00"), 1, null))
                .thenReturn(savedSet);

        LoggedSetResult result = workoutSessionService.logSet(10L, request);

        assertFalse(result.isPersonalRecord());
        assertEquals(new BigDecimal("200.00"), result.calculated1RM());
    }

    @Test
    void logSet_cardioWithNullWeightAndReps_skipsPrQueryAndReturnsFalse() {
        WorkoutSession activeSession = activeSession(10L, 5L);
        LogSetRequest request = new LogSetRequest(24L, null, null, null, 1200);
        ExerciseSet savedSet = new ExerciseSet(
                103L, 10L, 24L, 1, null, null, 1200, START_TIME
        );

        when(workoutSessionRepository.findById(10L)).thenReturn(Optional.of(activeSession));
        when(exerciseRepository.existsActiveById(24L)).thenReturn(true);
        when(exerciseSetRepository.findNextSetNumber(10L, 24L)).thenReturn(1);
        when(exerciseSetRepository.createSet(10L, 24L, 1, null, null, 1200)).thenReturn(savedSet);

        LoggedSetResult result = workoutSessionService.logSet(10L, request);

        assertFalse(result.isPersonalRecord());
        assertNull(result.calculated1RM());
        verify(exerciseSetRepository, never()).findRunningPrE1rm(anyLong());
    }

    @Test
    void logSet_crossDayExercise_succeedsWithoutCheckingWorkoutDayMatch() {
        // Session is for workoutDayId = 1, logging an active exercise (id = 20) from another day (ADR-07)
        WorkoutSession activeSession = activeSession(10L, 1L);
        LogSetRequest request = new LogSetRequest(20L, null, new BigDecimal("80.00"), 12, null);
        ExerciseSet savedSet = new ExerciseSet(
                104L, 10L, 20L, 1, new BigDecimal("80.00"), 12, null, START_TIME
        );

        when(workoutSessionRepository.findById(10L)).thenReturn(Optional.of(activeSession));
        when(exerciseRepository.existsActiveById(20L)).thenReturn(true);
        when(exerciseSetRepository.findNextSetNumber(10L, 20L)).thenReturn(1);
        when(exerciseSetRepository.findRunningPrE1rm(20L)).thenReturn(Optional.empty());
        when(exerciseSetRepository.createSet(10L, 20L, 1, new BigDecimal("80.00"), 12, null))
                .thenReturn(savedSet);

        LoggedSetResult result = workoutSessionService.logSet(10L, request);

        assertEquals(20L, result.set().exerciseId());
        verify(exerciseRepository).existsActiveById(20L);
    }

    @Test
    void logSet_missingSession_throwsResourceNotFound() {
        LogSetRequest request = new LogSetRequest(5L, 1, new BigDecimal("100.00"), 8, null);
        when(workoutSessionRepository.findById(999L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> workoutSessionService.logSet(999L, request));
        verify(exerciseSetRepository, never()).createSet(anyLong(), anyLong(), anyInt(), any(), any(), any());
    }

    @Test
    void logSet_completedSession_throwsInvalidSessionState() {
        WorkoutSession completed = new WorkoutSession(
                10L, 1L, SessionStatus.COMPLETED, START_TIME, COMPLETE_TIME, null
        );
        LogSetRequest request = new LogSetRequest(5L, 1, new BigDecimal("100.00"), 8, null);
        when(workoutSessionRepository.findById(10L)).thenReturn(Optional.of(completed));

        assertThrows(InvalidSessionStateException.class, () -> workoutSessionService.logSet(10L, request));
        verify(exerciseSetRepository, never()).createSet(anyLong(), anyLong(), anyInt(), any(), any(), any());
    }

    @Test
    void logSet_missingOrInactiveExercise_throwsResourceNotFound() {
        WorkoutSession activeSession = activeSession(10L, 1L);
        LogSetRequest request = new LogSetRequest(999L, 1, new BigDecimal("100.00"), 8, null);

        when(workoutSessionRepository.findById(10L)).thenReturn(Optional.of(activeSession));
        when(exerciseRepository.existsActiveById(999L)).thenReturn(false);

        assertThrows(ResourceNotFoundException.class, () -> workoutSessionService.logSet(10L, request));
        verify(exerciseSetRepository, never()).createSet(anyLong(), anyLong(), anyInt(), any(), any(), any());
    }

    @Test
    void logSet_duplicateExplicitSetNumber_throwsDuplicateResource() {
        WorkoutSession activeSession = activeSession(10L, 1L);
        LogSetRequest request = new LogSetRequest(5L, 1, new BigDecimal("100.00"), 8, null);

        when(workoutSessionRepository.findById(10L)).thenReturn(Optional.of(activeSession));
        when(exerciseRepository.existsActiveById(5L)).thenReturn(true);
        when(exerciseSetRepository.findRunningPrE1rm(5L)).thenReturn(Optional.empty());
        when(exerciseSetRepository.createSet(10L, 5L, 1, new BigDecimal("100.00"), 8, null))
                .thenThrow(new DuplicateKeyException("exercise_sets_session_id_exercise_id_set_number_key"));

        assertThrows(DuplicateResourceException.class, () -> workoutSessionService.logSet(10L, request));
    }

    // --- completeSession ---

    @Test
    void completeSession_withNotesBody_updatesNotesAndReturnsSummary() {
        CompleteSessionRequest request = new CompleteSessionRequest("  Great pump  ");
        WorkoutSession completed = new WorkoutSession(
                10L, 1L, SessionStatus.COMPLETED, START_TIME, COMPLETE_TIME, "Great pump"
        );
        SessionStats stats = new SessionStats(6, new BigDecimal("5400.00"));

        when(workoutSessionRepository.completeSession(10L, true, "Great pump"))
                .thenReturn(Optional.of(completed));
        when(exerciseSetRepository.getSessionStats(10L)).thenReturn(stats);

        SessionSummary summary = workoutSessionService.completeSession(10L, request);

        assertEquals(10L, summary.id());
        assertEquals(SessionStatus.COMPLETED, summary.status());
        assertEquals("Great pump", summary.notes());
        assertEquals(2832L, summary.durationSeconds());
        assertEquals("00:47:12", summary.durationFormatted());
        assertEquals(6, summary.totalSets());
        assertEquals(new BigDecimal("5400.00"), summary.totalVolume());
    }

    @Test
    void completeSession_withoutBody_preservesExistingNotes() {
        WorkoutSession completed = new WorkoutSession(
                10L, 1L, SessionStatus.COMPLETED, START_TIME, COMPLETE_TIME, "Initial note"
        );
        SessionStats stats = new SessionStats(0, BigDecimal.ZERO);

        when(workoutSessionRepository.completeSession(10L, false, null))
                .thenReturn(Optional.of(completed));
        when(exerciseSetRepository.getSessionStats(10L)).thenReturn(stats);

        SessionSummary summary = workoutSessionService.completeSession(10L, null);

        assertEquals("Initial note", summary.notes());
        assertEquals(0, summary.totalSets());
        assertEquals(BigDecimal.ZERO, summary.totalVolume());
        verify(workoutSessionRepository).completeSession(10L, false, null);
    }

    @Test
    void completeSession_missingSession_throwsResourceNotFound() {
        when(workoutSessionRepository.completeSession(999L, false, null)).thenReturn(Optional.empty());
        when(workoutSessionRepository.findById(999L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> workoutSessionService.completeSession(999L, null));
        verify(exerciseSetRepository, never()).getSessionStats(anyLong());
    }

    @Test
    void completeSession_alreadyCompleted_throwsInvalidSessionState() {
        WorkoutSession alreadyCompleted = new WorkoutSession(
                10L, 1L, SessionStatus.COMPLETED, START_TIME, COMPLETE_TIME, null
        );
        when(workoutSessionRepository.completeSession(10L, false, null)).thenReturn(Optional.empty());
        when(workoutSessionRepository.findById(10L)).thenReturn(Optional.of(alreadyCompleted));

        assertThrows(InvalidSessionStateException.class, () -> workoutSessionService.completeSession(10L, null));
        verify(exerciseSetRepository, never()).getSessionStats(anyLong());
    }

    // --- abandonSession ---

    @Test
    void abandonSession_withNotesBody_trimsNotesAndReturnsAbandonedSession() {
        AbandonSessionRequest request = new AbandonSessionRequest("  Started wrong day  ");
        WorkoutSession abandoned = new WorkoutSession(
                10L, 1L, SessionStatus.ABANDONED, START_TIME, COMPLETE_TIME, "Started wrong day"
        );
        when(workoutSessionRepository.abandonSession(10L, true, "Started wrong day"))
                .thenReturn(Optional.of(abandoned));

        WorkoutSession result = workoutSessionService.abandonSession(10L, request);

        assertEquals(abandoned, result);
        verify(workoutSessionRepository).abandonSession(10L, true, "Started wrong day");
        verify(workoutSessionRepository, never()).findById(anyLong());
    }

    @Test
    void abandonSession_withBlankNotesBody_clearsExistingNotes() {
        AbandonSessionRequest request = new AbandonSessionRequest("   ");
        WorkoutSession abandoned = new WorkoutSession(
                10L, 1L, SessionStatus.ABANDONED, START_TIME, COMPLETE_TIME, null
        );
        when(workoutSessionRepository.abandonSession(10L, true, null))
                .thenReturn(Optional.of(abandoned));

        WorkoutSession result = workoutSessionService.abandonSession(10L, request);

        assertNull(result.notes());
        verify(workoutSessionRepository).abandonSession(10L, true, null);
        verify(workoutSessionRepository, never()).findById(anyLong());
    }

    @Test
    void abandonSession_withoutBody_preservesExistingNotes() {
        WorkoutSession abandoned = new WorkoutSession(
                10L, 1L, SessionStatus.ABANDONED, START_TIME, COMPLETE_TIME, "Initial note"
        );
        when(workoutSessionRepository.abandonSession(10L, false, null))
                .thenReturn(Optional.of(abandoned));

        WorkoutSession result = workoutSessionService.abandonSession(10L, null);

        assertEquals(abandoned, result);
        verify(workoutSessionRepository).abandonSession(10L, false, null);
        verify(workoutSessionRepository, never()).findById(anyLong());
    }

    @Test
    void abandonSession_missingSession_throwsResourceNotFound() {
        when(workoutSessionRepository.abandonSession(999L, false, null)).thenReturn(Optional.empty());
        when(workoutSessionRepository.findById(999L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> workoutSessionService.abandonSession(999L, null));
        verify(workoutSessionRepository).findById(999L);
    }

    @Test
    void abandonSession_alreadyCompleted_throwsInvalidSessionState() {
        WorkoutSession completed = new WorkoutSession(
                10L, 1L, SessionStatus.COMPLETED, START_TIME, COMPLETE_TIME, null
        );
        when(workoutSessionRepository.abandonSession(10L, false, null)).thenReturn(Optional.empty());
        when(workoutSessionRepository.findById(10L)).thenReturn(Optional.of(completed));

        assertThrows(InvalidSessionStateException.class, () -> workoutSessionService.abandonSession(10L, null));
        verify(workoutSessionRepository).findById(10L);
    }

    @Test
    void abandonSession_alreadyAbandoned_throwsInvalidSessionState() {
        WorkoutSession alreadyAbandoned = new WorkoutSession(
                10L, 1L, SessionStatus.ABANDONED, START_TIME, COMPLETE_TIME, "Accidental start"
        );
        when(workoutSessionRepository.abandonSession(10L, false, null)).thenReturn(Optional.empty());
        when(workoutSessionRepository.findById(10L)).thenReturn(Optional.of(alreadyAbandoned));

        assertThrows(InvalidSessionStateException.class, () -> workoutSessionService.abandonSession(10L, null));
        verify(workoutSessionRepository).findById(10L);
    }

    private WorkoutSession activeSession(Long id, Long workoutDayId) {
        return new WorkoutSession(id, workoutDayId, SessionStatus.IN_PROGRESS, START_TIME, null, null);
    }
}