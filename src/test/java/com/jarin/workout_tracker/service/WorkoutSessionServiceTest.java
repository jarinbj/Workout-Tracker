package com.jarin.workout_tracker.service;

import com.jarin.workout_tracker.api.v1.dto.AbandonSessionRequest;
import com.jarin.workout_tracker.api.v1.dto.CompleteSessionRequest;
import com.jarin.workout_tracker.api.v1.dto.LogSetRequest;
import com.jarin.workout_tracker.api.v1.dto.StartSessionRequest;
import com.jarin.workout_tracker.domain.EquipmentType;
import com.jarin.workout_tracker.domain.ExerciseSet;
import com.jarin.workout_tracker.domain.LoggedSetResult;
import com.jarin.workout_tracker.domain.SessionDetail;
import com.jarin.workout_tracker.domain.SessionHeader;
import com.jarin.workout_tracker.domain.SessionSetDetail;
import com.jarin.workout_tracker.domain.SessionStats;
import com.jarin.workout_tracker.domain.SessionStatus;
import com.jarin.workout_tracker.domain.SessionSummary;
import com.jarin.workout_tracker.domain.WorkoutDay;
import com.jarin.workout_tracker.domain.WorkoutSession;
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
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WorkoutSessionServiceTest {

    private static final Long USER_ID = 1L;
    private static final Long OTHER_USER_ID = 2L;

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
    void startSession_validActiveDay_locksDayTrimsNotesAndReturnsSession() {
        StartSessionRequest request = new StartSessionRequest(1L, "  Feeling strong  ");
        WorkoutDay activeDay = activeDay(1L);
        WorkoutSession expected = new WorkoutSession(
                10L, 1L, SessionStatus.IN_PROGRESS, START_TIME, null, "Feeling strong"
        );

        when(workoutDayRepository.findByIdForUpdate(USER_ID, 1L)).thenReturn(Optional.of(activeDay));
        when(workoutSessionRepository.createSession(USER_ID, 1L, "Feeling strong")).thenReturn(expected);

        WorkoutSession result = workoutSessionService.startSession(USER_ID, request);

        assertEquals(expected, result);
        verify(workoutDayRepository).findByIdForUpdate(USER_ID, 1L);
        verify(workoutSessionRepository).createSession(USER_ID, 1L, "Feeling strong");
    }

    @Test
    void startSession_blankNotes_normalizesToNull() {
        StartSessionRequest request = new StartSessionRequest(1L, "   ");
        WorkoutDay activeDay = activeDay(1L);
        WorkoutSession expected = new WorkoutSession(
                10L, 1L, SessionStatus.IN_PROGRESS, START_TIME, null, null
        );

        when(workoutDayRepository.findByIdForUpdate(USER_ID, 1L)).thenReturn(Optional.of(activeDay));
        when(workoutSessionRepository.createSession(USER_ID, 1L, null)).thenReturn(expected);

        WorkoutSession result = workoutSessionService.startSession(USER_ID, request);

        assertNull(result.notes());
        verify(workoutDayRepository).findByIdForUpdate(USER_ID, 1L);
        verify(workoutSessionRepository).createSession(USER_ID, 1L, null);
    }

    @Test
    void startSession_missingOrOtherUsersDay_throwsResourceNotFound() {
        StartSessionRequest request = new StartSessionRequest(99L, null);
        when(workoutDayRepository.findByIdForUpdate(OTHER_USER_ID, 99L)).thenReturn(Optional.empty());

        ResourceNotFoundException ex = assertThrows(
                ResourceNotFoundException.class,
                () -> workoutSessionService.startSession(OTHER_USER_ID, request)
        );
        assertEquals("Workout day not found for id: 99", ex.getMessage());
        verify(workoutSessionRepository, never()).createSession(anyLong(), anyLong(), any());
    }

    @Test
    void startSession_inactiveDay_throwsResourceNotFound() {
        StartSessionRequest request = new StartSessionRequest(5L, null);
        WorkoutDay archivedDay = new WorkoutDay(5L, "Cardio & Core", 5, false);
        when(workoutDayRepository.findByIdForUpdate(USER_ID, 5L)).thenReturn(Optional.of(archivedDay));

        ResourceNotFoundException ex = assertThrows(
                ResourceNotFoundException.class,
                () -> workoutSessionService.startSession(USER_ID, request)
        );
        assertEquals("Workout day not found for id: 5", ex.getMessage());
        verify(workoutSessionRepository, never()).createSession(anyLong(), anyLong(), any());
    }

    @Test
    void startSession_activeSessionExists_throwsInvalidSessionState() {
        StartSessionRequest request = new StartSessionRequest(1L, null);
        when(workoutDayRepository.findByIdForUpdate(USER_ID, 1L)).thenReturn(Optional.of(activeDay(1L)));
        when(workoutSessionRepository.createSession(USER_ID, 1L, null))
                .thenThrow(new DuplicateKeyException("idx_one_active_session"));

        assertThrows(InvalidSessionStateException.class, () -> workoutSessionService.startSession(USER_ID, request));
    }

    // --- logSet ---

    @Test
    void logSet_allNullMetrics_throwsInvalidRequestBeforeLockingSession() {
        LogSetRequest request = new LogSetRequest(5L, null, null, null, null);

        assertThrows(InvalidRequestException.class, () -> workoutSessionService.logSet(USER_ID, 10L, request));
        verify(workoutSessionRepository, never()).findByIdForUpdate(anyLong(), anyLong());
        verify(exerciseRepository, never()).existsActiveById(anyLong(), anyLong());
        verify(exerciseSetRepository, never()).createSet(anyLong(), anyLong(), anyInt(), any(), any(), any());
    }

    @Test
    void logSet_weightOnlyWithoutRepsOrDuration_throwsInvalidRequestBeforeLockingSession() {
        LogSetRequest request = new LogSetRequest(5L, null, new BigDecimal("135.00"), null, null);

        assertThrows(InvalidRequestException.class, () -> workoutSessionService.logSet(USER_ID, 10L, request));
        verify(workoutSessionRepository, never()).findByIdForUpdate(anyLong(), anyLong());
        verify(exerciseSetRepository, never()).createSet(anyLong(), anyLong(), anyInt(), any(), any(), any());
    }

    @Test
    void logSet_omittedSetNumber_locksSessionAutoIncrementsAndFlagsPrTrue() {
        WorkoutSession activeSession = activeSession(10L, 1L);
        LogSetRequest request = new LogSetRequest(5L, null, new BigDecimal("105.00"), 10, null);
        ExerciseSet savedSet = new ExerciseSet(
                100L, 10L, 5L, 2, new BigDecimal("105.00"), 10, null, START_TIME
        );

        when(workoutSessionRepository.findByIdForUpdate(USER_ID, 10L)).thenReturn(Optional.of(activeSession));
        when(exerciseRepository.existsActiveById(USER_ID, 5L)).thenReturn(true);
        when(exerciseSetRepository.findNextSetNumber(10L, 5L)).thenReturn(2);
        when(exerciseSetRepository.findRunningPrE1rm(USER_ID, 5L)).thenReturn(Optional.of(new BigDecimal("133.33")));
        when(exerciseSetRepository.createSet(10L, 5L, 2, new BigDecimal("105.00"), 10, null))
                .thenReturn(savedSet);

        LoggedSetResult result = workoutSessionService.logSet(USER_ID, 10L, request);

        assertEquals(savedSet, result.set());
        assertTrue(result.isPersonalRecord());
        assertEquals(new BigDecimal("140.00"), result.calculated1RM());
        verify(workoutSessionRepository).findByIdForUpdate(USER_ID, 10L);
        verify(exerciseSetRepository).findNextSetNumber(10L, 5L);
    }

    @Test
    void logSet_singleDivisionEpleyHalfCentBoundary_roundsHalfUpWithoutDrift() {
        WorkoutSession activeSession = activeSession(10L, 1L);
        LogSetRequest request = new LogSetRequest(5L, 1, new BigDecimal("200.25"), 7, null);
        ExerciseSet savedSet = new ExerciseSet(
                105L, 10L, 5L, 1, new BigDecimal("200.25"), 7, null, START_TIME
        );

        when(workoutSessionRepository.findByIdForUpdate(USER_ID, 10L)).thenReturn(Optional.of(activeSession));
        when(exerciseRepository.existsActiveById(USER_ID, 5L)).thenReturn(true);
        when(exerciseSetRepository.findRunningPrE1rm(USER_ID, 5L)).thenReturn(Optional.of(new BigDecimal("246.97")));
        when(exerciseSetRepository.createSet(10L, 5L, 1, new BigDecimal("200.25"), 7, null))
                .thenReturn(savedSet);

        LoggedSetResult result = workoutSessionService.logSet(USER_ID, 10L, request);

        assertEquals(new BigDecimal("246.98"), result.calculated1RM());
        assertTrue(result.isPersonalRecord());
    }

    @Test
    void logSet_maxWeightAndRepsBoundary_calculatesE1rmWithoutOverflow() {
        WorkoutSession activeSession = activeSession(10L, 1L);
        LogSetRequest request = new LogSetRequest(5L, 1000, new BigDecimal("9999.99"), 10000, null);
        ExerciseSet savedSet = new ExerciseSet(
                107L, 10L, 5L, 1000, new BigDecimal("9999.99"), 10000, null, START_TIME
        );

        when(workoutSessionRepository.findByIdForUpdate(USER_ID, 10L)).thenReturn(Optional.of(activeSession));
        when(exerciseRepository.existsActiveById(USER_ID, 5L)).thenReturn(true);
        when(exerciseSetRepository.findRunningPrE1rm(USER_ID, 5L)).thenReturn(Optional.of(new BigDecimal("3343329.98")));
        when(exerciseSetRepository.createSet(10L, 5L, 1000, new BigDecimal("9999.99"), 10000, null))
                .thenReturn(savedSet);

        LoggedSetResult result = workoutSessionService.logSet(USER_ID, 10L, request);

        assertEquals(new BigDecimal("3343329.99"), result.calculated1RM());
        assertTrue(result.isPersonalRecord());
    }

    @Test
    void logSet_explicitSetNumber_skipsAutoIncrementAndTieIsNotPr() {
        WorkoutSession activeSession = activeSession(10L, 1L);
        LogSetRequest request = new LogSetRequest(5L, 3, new BigDecimal("100.00"), 10, null);
        ExerciseSet savedSet = new ExerciseSet(
                101L, 10L, 5L, 3, new BigDecimal("100.00"), 10, null, START_TIME
        );

        when(workoutSessionRepository.findByIdForUpdate(USER_ID, 10L)).thenReturn(Optional.of(activeSession));
        when(exerciseRepository.existsActiveById(USER_ID, 5L)).thenReturn(true);
        when(exerciseSetRepository.findRunningPrE1rm(USER_ID, 5L)).thenReturn(Optional.of(new BigDecimal("133.33")));
        when(exerciseSetRepository.createSet(10L, 5L, 3, new BigDecimal("100.00"), 10, null))
                .thenReturn(savedSet);

        LoggedSetResult result = workoutSessionService.logSet(USER_ID, 10L, request);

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

        when(workoutSessionRepository.findByIdForUpdate(USER_ID, 10L)).thenReturn(Optional.of(activeSession));
        when(exerciseRepository.existsActiveById(USER_ID, 5L)).thenReturn(true);
        when(exerciseSetRepository.findRunningPrE1rm(USER_ID, 5L)).thenReturn(Optional.empty());
        when(exerciseSetRepository.createSet(10L, 5L, 1, new BigDecimal("200.00"), 1, null))
                .thenReturn(savedSet);

        LoggedSetResult result = workoutSessionService.logSet(USER_ID, 10L, request);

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

        when(workoutSessionRepository.findByIdForUpdate(USER_ID, 10L)).thenReturn(Optional.of(activeSession));
        when(exerciseRepository.existsActiveById(USER_ID, 24L)).thenReturn(true);
        when(exerciseSetRepository.findNextSetNumber(10L, 24L)).thenReturn(1);
        when(exerciseSetRepository.createSet(10L, 24L, 1, null, null, 1200)).thenReturn(savedSet);

        LoggedSetResult result = workoutSessionService.logSet(USER_ID, 10L, request);

        assertFalse(result.isPersonalRecord());
        assertNull(result.calculated1RM());
        verify(exerciseSetRepository, never()).findRunningPrE1rm(anyLong(), anyLong());
    }

    @Test
    void logSet_weightedTimedSetWithNullReps_skipsPrQueryAndReturnsNullE1rm() {
        WorkoutSession activeSession = activeSession(10L, 5L);
        LogSetRequest request = new LogSetRequest(30L, null, new BigDecimal("25.00"), null, 60);
        ExerciseSet savedSet = new ExerciseSet(
                106L, 10L, 30L, 1, new BigDecimal("25.00"), null, 60, START_TIME
        );

        when(workoutSessionRepository.findByIdForUpdate(USER_ID, 10L)).thenReturn(Optional.of(activeSession));
        when(exerciseRepository.existsActiveById(USER_ID, 30L)).thenReturn(true);
        when(exerciseSetRepository.findNextSetNumber(10L, 30L)).thenReturn(1);
        when(exerciseSetRepository.createSet(10L, 30L, 1, new BigDecimal("25.00"), null, 60)).thenReturn(savedSet);

        LoggedSetResult result = workoutSessionService.logSet(USER_ID, 10L, request);

        assertEquals(savedSet, result.set());
        assertFalse(result.isPersonalRecord());
        assertNull(result.calculated1RM());
        verify(exerciseSetRepository, never()).findRunningPrE1rm(anyLong(), anyLong());
    }

    @Test
    void logSet_crossDayExercise_succeedsWithoutCheckingWorkoutDayMatch() {
        WorkoutSession activeSession = activeSession(10L, 1L);
        LogSetRequest request = new LogSetRequest(20L, null, new BigDecimal("80.00"), 12, null);
        ExerciseSet savedSet = new ExerciseSet(
                104L, 10L, 20L, 1, new BigDecimal("80.00"), 12, null, START_TIME
        );

        when(workoutSessionRepository.findByIdForUpdate(USER_ID, 10L)).thenReturn(Optional.of(activeSession));
        when(exerciseRepository.existsActiveById(USER_ID, 20L)).thenReturn(true);
        when(exerciseSetRepository.findNextSetNumber(10L, 20L)).thenReturn(1);
        when(exerciseSetRepository.findRunningPrE1rm(USER_ID, 20L)).thenReturn(Optional.empty());
        when(exerciseSetRepository.createSet(10L, 20L, 1, new BigDecimal("80.00"), 12, null))
                .thenReturn(savedSet);

        LoggedSetResult result = workoutSessionService.logSet(USER_ID, 10L, request);

        assertEquals(20L, result.set().exerciseId());
        verify(exerciseRepository).existsActiveById(USER_ID, 20L);
    }

    @Test
    void logSet_missingOrOtherUsersSession_throwsResourceNotFound() {
        LogSetRequest request = new LogSetRequest(5L, 1, new BigDecimal("100.00"), 8, null);
        when(workoutSessionRepository.findByIdForUpdate(OTHER_USER_ID, 10L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> workoutSessionService.logSet(OTHER_USER_ID, 10L, request));
        verify(exerciseSetRepository, never()).createSet(anyLong(), anyLong(), anyInt(), any(), any(), any());
    }

    @Test
    void logSet_completedSession_throwsInvalidSessionState() {
        WorkoutSession completed = new WorkoutSession(
                10L, 1L, SessionStatus.COMPLETED, START_TIME, COMPLETE_TIME, null
        );
        LogSetRequest request = new LogSetRequest(5L, 1, new BigDecimal("100.00"), 8, null);
        when(workoutSessionRepository.findByIdForUpdate(USER_ID, 10L)).thenReturn(Optional.of(completed));

        assertThrows(InvalidSessionStateException.class, () -> workoutSessionService.logSet(USER_ID, 10L, request));
        verify(exerciseSetRepository, never()).createSet(anyLong(), anyLong(), anyInt(), any(), any(), any());
    }

    @Test
    void logSet_missingInactiveOrOtherUsersExercise_throwsResourceNotFound() {
        WorkoutSession activeSession = activeSession(10L, 1L);
        LogSetRequest request = new LogSetRequest(999L, 1, new BigDecimal("100.00"), 8, null);

        when(workoutSessionRepository.findByIdForUpdate(USER_ID, 10L)).thenReturn(Optional.of(activeSession));
        when(exerciseRepository.existsActiveById(USER_ID, 999L)).thenReturn(false);

        assertThrows(ResourceNotFoundException.class, () -> workoutSessionService.logSet(USER_ID, 10L, request));
        verify(exerciseSetRepository, never()).createSet(anyLong(), anyLong(), anyInt(), any(), any(), any());
    }

    @Test
    void logSet_duplicateExplicitSetNumber_throwsDuplicateResource() {
        WorkoutSession activeSession = activeSession(10L, 1L);
        LogSetRequest request = new LogSetRequest(5L, 1, new BigDecimal("100.00"), 8, null);

        when(workoutSessionRepository.findByIdForUpdate(USER_ID, 10L)).thenReturn(Optional.of(activeSession));
        when(exerciseRepository.existsActiveById(USER_ID, 5L)).thenReturn(true);
        when(exerciseSetRepository.findRunningPrE1rm(USER_ID, 5L)).thenReturn(Optional.empty());
        when(exerciseSetRepository.createSet(10L, 5L, 1, new BigDecimal("100.00"), 8, null))
                .thenThrow(new DuplicateKeyException("exercise_sets_session_id_exercise_id_set_number_key"));

        assertThrows(DuplicateResourceException.class, () -> workoutSessionService.logSet(USER_ID, 10L, request));
    }

    // --- completeSession ---

    @Test
    void completeSession_withNotesBody_updatesNotesAndReturnsSummary() {
        CompleteSessionRequest request = new CompleteSessionRequest("  Great pump  ");
        WorkoutSession completed = new WorkoutSession(
                10L, 1L, SessionStatus.COMPLETED, START_TIME, COMPLETE_TIME, "Great pump"
        );
        SessionStats stats = new SessionStats(6, new BigDecimal("5400.00"));

        when(workoutSessionRepository.completeSession(USER_ID, 10L, true, "Great pump"))
                .thenReturn(Optional.of(completed));
        when(exerciseSetRepository.getSessionStats(USER_ID, 10L)).thenReturn(stats);

        SessionSummary summary = workoutSessionService.completeSession(USER_ID, 10L, request);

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

        when(workoutSessionRepository.completeSession(USER_ID, 10L, false, null))
                .thenReturn(Optional.of(completed));
        when(exerciseSetRepository.getSessionStats(USER_ID, 10L)).thenReturn(stats);

        SessionSummary summary = workoutSessionService.completeSession(USER_ID, 10L, null);

        assertEquals("Initial note", summary.notes());
        assertEquals(0, summary.totalSets());
        assertEquals(BigDecimal.ZERO, summary.totalVolume());
        verify(workoutSessionRepository).completeSession(USER_ID, 10L, false, null);
    }

    @Test
    void completeSession_withEmptyOrNullNotesPayload_preservesExistingNotes() {
        WorkoutSession completed = new WorkoutSession(
                10L, 1L, SessionStatus.COMPLETED, START_TIME, COMPLETE_TIME, "Initial note"
        );
        SessionStats stats = new SessionStats(0, BigDecimal.ZERO);

        when(workoutSessionRepository.completeSession(USER_ID, 10L, false, null))
                .thenReturn(Optional.of(completed));
        when(exerciseSetRepository.getSessionStats(USER_ID, 10L)).thenReturn(stats);

        SessionSummary summary = workoutSessionService.completeSession(USER_ID, 10L, new CompleteSessionRequest(null));

        assertEquals("Initial note", summary.notes());
        verify(workoutSessionRepository).completeSession(USER_ID, 10L, false, null);
    }

    @Test
    void completeSession_withBlankNotesBody_clearsExistingNotes() {
        WorkoutSession completed = new WorkoutSession(
                10L, 1L, SessionStatus.COMPLETED, START_TIME, COMPLETE_TIME, null
        );
        SessionStats stats = new SessionStats(0, BigDecimal.ZERO);

        when(workoutSessionRepository.completeSession(USER_ID, 10L, true, null))
                .thenReturn(Optional.of(completed));
        when(exerciseSetRepository.getSessionStats(USER_ID, 10L)).thenReturn(stats);

        SessionSummary summary = workoutSessionService.completeSession(USER_ID, 10L, new CompleteSessionRequest("   "));

        assertNull(summary.notes());
        verify(workoutSessionRepository).completeSession(USER_ID, 10L, true, null);
    }

    @Test
    void completeSession_missingOrOtherUsersSession_throwsResourceNotFound() {
        when(workoutSessionRepository.completeSession(OTHER_USER_ID, 10L, false, null)).thenReturn(Optional.empty());
        when(workoutSessionRepository.findById(OTHER_USER_ID, 10L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> workoutSessionService.completeSession(OTHER_USER_ID, 10L, null));
        verify(exerciseSetRepository, never()).getSessionStats(anyLong(), anyLong());
    }

    @Test
    void completeSession_alreadyCompleted_throwsInvalidSessionState() {
        WorkoutSession alreadyCompleted = new WorkoutSession(
                10L, 1L, SessionStatus.COMPLETED, START_TIME, COMPLETE_TIME, null
        );
        when(workoutSessionRepository.completeSession(USER_ID, 10L, false, null)).thenReturn(Optional.empty());
        when(workoutSessionRepository.findById(USER_ID, 10L)).thenReturn(Optional.of(alreadyCompleted));

        assertThrows(InvalidSessionStateException.class, () -> workoutSessionService.completeSession(USER_ID, 10L, null));
        verify(exerciseSetRepository, never()).getSessionStats(anyLong(), anyLong());
    }

    // --- abandonSession ---

    @Test
    void abandonSession_withNotesBody_trimsNotesAndReturnsAbandonedSession() {
        AbandonSessionRequest request = new AbandonSessionRequest("  Started wrong day  ");
        WorkoutSession abandoned = new WorkoutSession(
                10L, 1L, SessionStatus.ABANDONED, START_TIME, COMPLETE_TIME, "Started wrong day"
        );
        when(workoutSessionRepository.abandonSession(USER_ID, 10L, true, "Started wrong day"))
                .thenReturn(Optional.of(abandoned));

        WorkoutSession result = workoutSessionService.abandonSession(USER_ID, 10L, request);

        assertEquals(abandoned, result);
        verify(workoutSessionRepository).abandonSession(USER_ID, 10L, true, "Started wrong day");
        verify(workoutSessionRepository, never()).findById(anyLong(), anyLong());
    }

    @Test
    void abandonSession_withBlankNotesBody_clearsExistingNotes() {
        AbandonSessionRequest request = new AbandonSessionRequest("   ");
        WorkoutSession abandoned = new WorkoutSession(
                10L, 1L, SessionStatus.ABANDONED, START_TIME, COMPLETE_TIME, null
        );
        when(workoutSessionRepository.abandonSession(USER_ID, 10L, true, null))
                .thenReturn(Optional.of(abandoned));

        WorkoutSession result = workoutSessionService.abandonSession(USER_ID, 10L, request);

        assertNull(result.notes());
        verify(workoutSessionRepository).abandonSession(USER_ID, 10L, true, null);
        verify(workoutSessionRepository, never()).findById(anyLong(), anyLong());
    }

    @Test
    void abandonSession_withoutBody_preservesExistingNotes() {
        WorkoutSession abandoned = new WorkoutSession(
                10L, 1L, SessionStatus.ABANDONED, START_TIME, COMPLETE_TIME, "Initial note"
        );
        when(workoutSessionRepository.abandonSession(USER_ID, 10L, false, null))
                .thenReturn(Optional.of(abandoned));

        WorkoutSession result = workoutSessionService.abandonSession(USER_ID, 10L, null);

        assertEquals(abandoned, result);
        verify(workoutSessionRepository).abandonSession(USER_ID, 10L, false, null);
        verify(workoutSessionRepository, never()).findById(anyLong(), anyLong());
    }

    @Test
    void abandonSession_withEmptyOrNullNotesPayload_preservesExistingNotes() {
        WorkoutSession abandoned = new WorkoutSession(
                10L, 1L, SessionStatus.ABANDONED, START_TIME, COMPLETE_TIME, "Initial note"
        );
        when(workoutSessionRepository.abandonSession(USER_ID, 10L, false, null))
                .thenReturn(Optional.of(abandoned));

        WorkoutSession result = workoutSessionService.abandonSession(USER_ID, 10L, new AbandonSessionRequest(null));

        assertEquals("Initial note", result.notes());
        verify(workoutSessionRepository).abandonSession(USER_ID, 10L, false, null);
        verify(workoutSessionRepository, never()).findById(anyLong(), anyLong());
    }

    @Test
    void abandonSession_missingOrOtherUsersSession_throwsResourceNotFound() {
        when(workoutSessionRepository.abandonSession(OTHER_USER_ID, 10L, false, null)).thenReturn(Optional.empty());
        when(workoutSessionRepository.findById(OTHER_USER_ID, 10L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> workoutSessionService.abandonSession(OTHER_USER_ID, 10L, null));
        verify(workoutSessionRepository).findById(OTHER_USER_ID, 10L);
    }

    @Test
    void abandonSession_alreadyCompleted_throwsInvalidSessionState() {
        WorkoutSession completed = new WorkoutSession(
                10L, 1L, SessionStatus.COMPLETED, START_TIME, COMPLETE_TIME, null
        );
        when(workoutSessionRepository.abandonSession(USER_ID, 10L, false, null)).thenReturn(Optional.empty());
        when(workoutSessionRepository.findById(USER_ID, 10L)).thenReturn(Optional.of(completed));

        assertThrows(InvalidSessionStateException.class, () -> workoutSessionService.abandonSession(USER_ID, 10L, null));
        verify(workoutSessionRepository).findById(USER_ID, 10L);
    }

    @Test
    void abandonSession_alreadyAbandoned_throwsInvalidSessionState() {
        WorkoutSession alreadyAbandoned = new WorkoutSession(
                10L, 1L, SessionStatus.ABANDONED, START_TIME, COMPLETE_TIME, "Accidental start"
        );
        when(workoutSessionRepository.abandonSession(USER_ID, 10L, false, null)).thenReturn(Optional.empty());
        when(workoutSessionRepository.findById(USER_ID, 10L)).thenReturn(Optional.of(alreadyAbandoned));

        assertThrows(InvalidSessionStateException.class, () -> workoutSessionService.abandonSession(USER_ID, 10L, null));
        verify(workoutSessionRepository).findById(USER_ID, 10L);
    }

    // --- getSessionDetail ---

    @Test
    void getSessionDetail_foundWithSets_returnsHeaderAndSets() {
        SessionHeader header = new SessionHeader(
                10L, 1L, "Chest & Triceps", SessionStatus.IN_PROGRESS, START_TIME, null, "Morning lift"
        );
        SessionSetDetail set1 = new SessionSetDetail(
                100L, 1L, "Chest Press Machine", "Chest", EquipmentType.MACHINE,
                1, new BigDecimal("150.00"), 10, null, START_TIME.plusSeconds(120)
        );
        SessionSetDetail crossDaySet = new SessionSetDetail(
                101L, 24L, "Stair Climber", "Cardio", EquipmentType.CARDIO,
                1, null, null, 900, START_TIME.plusSeconds(600)
        );

        when(workoutSessionRepository.findByIdWithWorkoutDay(USER_ID, 10L)).thenReturn(Optional.of(header));
        when(exerciseSetRepository.findSetsBySessionId(USER_ID, 10L)).thenReturn(List.of(set1, crossDaySet));

        SessionDetail detail = workoutSessionService.getSessionDetail(USER_ID, 10L);

        assertEquals(10L, detail.id());
        assertEquals("Chest & Triceps", detail.workoutDayName());
        assertEquals(SessionStatus.IN_PROGRESS, detail.status());
        assertEquals(2, detail.sets().size());
        assertEquals("Chest Press Machine", detail.sets().get(0).exerciseName());
        assertEquals("Stair Climber", detail.sets().get(1).exerciseName());
        verify(workoutSessionRepository).findByIdWithWorkoutDay(USER_ID, 10L);
        verify(exerciseSetRepository).findSetsBySessionId(USER_ID, 10L);
    }

    @Test
    void getSessionDetail_foundWithZeroSets_returnsEmptySetsList() {
        SessionHeader header = new SessionHeader(
                10L, 1L, "Chest & Triceps", SessionStatus.IN_PROGRESS, START_TIME, null, null
        );

        when(workoutSessionRepository.findByIdWithWorkoutDay(USER_ID, 10L)).thenReturn(Optional.of(header));
        when(exerciseSetRepository.findSetsBySessionId(USER_ID, 10L)).thenReturn(List.of());

        SessionDetail detail = workoutSessionService.getSessionDetail(USER_ID, 10L);

        assertEquals(10L, detail.id());
        assertTrue(detail.sets().isEmpty());
        verify(exerciseSetRepository).findSetsBySessionId(USER_ID, 10L);
    }

    @Test
    void getSessionDetail_missingOrOtherUsersSession_throwsResourceNotFound() {
        when(workoutSessionRepository.findByIdWithWorkoutDay(OTHER_USER_ID, 10L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> workoutSessionService.getSessionDetail(OTHER_USER_ID, 10L));
        verify(exerciseSetRepository, never()).findSetsBySessionId(anyLong(), anyLong());
    }

    // --- deleteSet ---

    @Test
    void deleteSet_inProgressSessionAndMatchingSet_locksSessionAndDeletesSet() {
        WorkoutSession active = activeSession(10L, 1L);
        when(workoutSessionRepository.findByIdForUpdate(USER_ID, 10L)).thenReturn(Optional.of(active));
        when(exerciseSetRepository.deleteByIdAndSessionId(USER_ID, 10L, 100L)).thenReturn(1);

        workoutSessionService.deleteSet(USER_ID, 10L, 100L);

        verify(workoutSessionRepository).findByIdForUpdate(USER_ID, 10L);
        verify(exerciseSetRepository).deleteByIdAndSessionId(USER_ID, 10L, 100L);
    }

    @Test
    void deleteSet_missingOrOtherUsersSession_throwsResourceNotFound() {
        when(workoutSessionRepository.findByIdForUpdate(OTHER_USER_ID, 10L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> workoutSessionService.deleteSet(OTHER_USER_ID, 10L, 100L));
        verify(exerciseSetRepository, never()).deleteByIdAndSessionId(anyLong(), anyLong(), anyLong());
    }

    @Test
    void deleteSet_missingOrWrongSessionSetInActiveSession_throwsResourceNotFound() {
        WorkoutSession active = activeSession(10L, 1L);
        when(workoutSessionRepository.findByIdForUpdate(USER_ID, 10L)).thenReturn(Optional.of(active));
        when(exerciseSetRepository.deleteByIdAndSessionId(USER_ID, 10L, 555L)).thenReturn(0);

        assertThrows(ResourceNotFoundException.class, () -> workoutSessionService.deleteSet(USER_ID, 10L, 555L));
        verify(exerciseSetRepository).deleteByIdAndSessionId(USER_ID, 10L, 555L);
    }

    @Test
    void deleteSet_completedSession_throwsInvalidSessionState() {
        WorkoutSession completed = new WorkoutSession(
                10L, 1L, SessionStatus.COMPLETED, START_TIME, COMPLETE_TIME, null
        );
        when(workoutSessionRepository.findByIdForUpdate(USER_ID, 10L)).thenReturn(Optional.of(completed));

        assertThrows(InvalidSessionStateException.class, () -> workoutSessionService.deleteSet(USER_ID, 10L, 100L));
        verify(exerciseSetRepository, never()).deleteByIdAndSessionId(anyLong(), anyLong(), anyLong());
    }

    @Test
    void deleteSet_abandonedSession_throwsInvalidSessionState() {
        WorkoutSession abandoned = new WorkoutSession(
                10L, 1L, SessionStatus.ABANDONED, START_TIME, COMPLETE_TIME, null
        );
        when(workoutSessionRepository.findByIdForUpdate(USER_ID, 10L)).thenReturn(Optional.of(abandoned));

        assertThrows(InvalidSessionStateException.class, () -> workoutSessionService.deleteSet(USER_ID, 10L, 100L));
        verify(exerciseSetRepository, never()).deleteByIdAndSessionId(anyLong(), anyLong(), anyLong());
    }

    private WorkoutSession activeSession(Long id, Long workoutDayId) {
        return new WorkoutSession(id, workoutDayId, SessionStatus.IN_PROGRESS, START_TIME, null, null);
    }

    private WorkoutDay activeDay(Long id) {
        return new WorkoutDay(id, "Chest & Triceps", 1, true);
    }
}
