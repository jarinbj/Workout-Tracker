package com.jarin.workout_tracker.service;

import com.jarin.workout_tracker.domain.NextRotation;
import com.jarin.workout_tracker.domain.SessionStatus;
import com.jarin.workout_tracker.domain.WorkoutDay;
import com.jarin.workout_tracker.domain.WorkoutDayLastSession;
import com.jarin.workout_tracker.domain.WorkoutSession;
import com.jarin.workout_tracker.exception.ResourceNotFoundException;
import com.jarin.workout_tracker.repository.WorkoutDayRepository;
import com.jarin.workout_tracker.repository.WorkoutSessionRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RotationServiceTest {

    private static final Long USER_ID = 1L;

    @Mock
    private WorkoutDayRepository workoutDayRepository;
    @Mock
    private WorkoutSessionRepository workoutSessionRepository;
    @Mock
    private WorkoutDayService workoutDayService;

    @InjectMocks
    private RotationService rotationService;

    @Test
    void getNextRotation_prioritizesActiveInProgressSession() {
        WorkoutSession activeSession = new WorkoutSession(
                42L, 2L, SessionStatus.IN_PROGRESS, Instant.parse("2026-12-15T18:00:00Z"), null, "Shoulder felt tight"
        );
        WorkoutDay deactivatedDay = new WorkoutDay(2L, "Back & Biceps", 2, false);
        WorkoutDayLastSession expectedLastSession = new WorkoutDayLastSession(deactivatedDay, List.of());

        when(workoutSessionRepository.findActiveSession(USER_ID)).thenReturn(Optional.of(activeSession));
        when(workoutDayRepository.findById(USER_ID, 2L)).thenReturn(Optional.of(deactivatedDay));
        when(workoutDayService.assembleLastSession(USER_ID, deactivatedDay)).thenReturn(expectedLastSession);

        NextRotation result = rotationService.getNextRotation(USER_ID);

        assertEquals(activeSession, result.activeSession());
        assertEquals(expectedLastSession, result.workoutDayLastSession());
        verify(workoutDayRepository, never()).findAllActive(USER_ID);
        verify(workoutSessionRepository, never()).findLatestCompletedRotationOrder(USER_ID);
    }

    @Test
    void getNextRotation_throwsNotFoundWhenNoActiveWorkoutDaysExist() {
        when(workoutSessionRepository.findActiveSession(USER_ID)).thenReturn(Optional.empty());
        when(workoutDayRepository.findAllActive(USER_ID)).thenReturn(List.of());

        assertThrows(ResourceNotFoundException.class, () -> rotationService.getNextRotation(USER_ID));
        verify(workoutSessionRepository, never()).findLatestCompletedRotationOrder(USER_ID);
        verifyNoInteractions(workoutDayService);
    }

    @Test
    void getNextRotation_defaultsToFirstActiveDayWhenNoCompletedHistory() {
        WorkoutDay day1 = new WorkoutDay(1L, "Chest & Triceps", 1, true);
        WorkoutDay day2 = new WorkoutDay(2L, "Back & Biceps", 2, true);
        WorkoutDayLastSession expectedLastSession = new WorkoutDayLastSession(day1, List.of());

        when(workoutSessionRepository.findActiveSession(USER_ID)).thenReturn(Optional.empty());
        when(workoutDayRepository.findAllActive(USER_ID)).thenReturn(List.of(day1, day2));
        when(workoutSessionRepository.findLatestCompletedRotationOrder(USER_ID)).thenReturn(Optional.empty());
        when(workoutDayService.assembleLastSession(USER_ID, day1)).thenReturn(expectedLastSession);

        NextRotation result = rotationService.getNextRotation(USER_ID);

        assertNull(result.activeSession());
        assertEquals(expectedLastSession, result.workoutDayLastSession());
    }

    @Test
    void getNextRotation_advancesToNextActiveDay() {
        WorkoutDay day1 = new WorkoutDay(1L, "Chest & Triceps", 1, true);
        WorkoutDay day2 = new WorkoutDay(2L, "Back & Biceps", 2, true);
        WorkoutDay day3 = new WorkoutDay(3L, "Legs & Lower Body", 3, true);
        WorkoutDayLastSession expectedLastSession = new WorkoutDayLastSession(day2, List.of());

        when(workoutSessionRepository.findActiveSession(USER_ID)).thenReturn(Optional.empty());
        when(workoutDayRepository.findAllActive(USER_ID)).thenReturn(List.of(day1, day2, day3));
        when(workoutSessionRepository.findLatestCompletedRotationOrder(USER_ID)).thenReturn(Optional.of(1));
        when(workoutDayService.assembleLastSession(USER_ID, day2)).thenReturn(expectedLastSession);

        NextRotation result = rotationService.getNextRotation(USER_ID);

        assertNull(result.activeSession());
        assertEquals(day2, result.workoutDayLastSession().workoutDay());
    }

    @Test
    void getNextRotation_skipsInactiveDays() {
        WorkoutDay day1 = new WorkoutDay(1L, "Chest & Triceps", 1, true);
        WorkoutDay day3 = new WorkoutDay(3L, "Legs & Lower Body", 3, true);
        WorkoutDay day5 = new WorkoutDay(5L, "Cardio & Core", 5, true);
        WorkoutDayLastSession expectedLastSession = new WorkoutDayLastSession(day3, List.of());

        when(workoutSessionRepository.findActiveSession(USER_ID)).thenReturn(Optional.empty());
        when(workoutDayRepository.findAllActive(USER_ID)).thenReturn(List.of(day1, day3, day5));
        when(workoutSessionRepository.findLatestCompletedRotationOrder(USER_ID)).thenReturn(Optional.of(1));
        when(workoutDayService.assembleLastSession(USER_ID, day3)).thenReturn(expectedLastSession);

        NextRotation result = rotationService.getNextRotation(USER_ID);

        assertNull(result.activeSession());
        assertEquals(day3, result.workoutDayLastSession().workoutDay());
    }

    @Test
    void getNextRotation_advancesPastDeactivatedLastCompletedDay() {
        WorkoutDay day1 = new WorkoutDay(1L, "Chest & Triceps", 1, true);
        WorkoutDay day3 = new WorkoutDay(3L, "Legs & Lower Body", 3, true);
        WorkoutDay day5 = new WorkoutDay(5L, "Cardio & Core", 5, true);
        WorkoutDayLastSession expectedLastSession = new WorkoutDayLastSession(day3, List.of());

        when(workoutSessionRepository.findActiveSession(USER_ID)).thenReturn(Optional.empty());
        when(workoutDayRepository.findAllActive(USER_ID)).thenReturn(List.of(day1, day3, day5));
        when(workoutSessionRepository.findLatestCompletedRotationOrder(USER_ID)).thenReturn(Optional.of(2));
        when(workoutDayService.assembleLastSession(USER_ID, day3)).thenReturn(expectedLastSession);

        NextRotation result = rotationService.getNextRotation(USER_ID);

        assertNull(result.activeSession());
        assertEquals(day3, result.workoutDayLastSession().workoutDay());
    }

    @Test
    void getNextRotation_wrapsAroundFromLastDayToFirst() {
        WorkoutDay day1 = new WorkoutDay(1L, "Chest & Triceps", 1, true);
        WorkoutDay day2 = new WorkoutDay(2L, "Back & Biceps", 2, true);
        WorkoutDay day5 = new WorkoutDay(5L, "Cardio & Core", 5, true);
        WorkoutDayLastSession expectedLastSession = new WorkoutDayLastSession(day1, List.of());

        when(workoutSessionRepository.findActiveSession(USER_ID)).thenReturn(Optional.empty());
        when(workoutDayRepository.findAllActive(USER_ID)).thenReturn(List.of(day1, day2, day5));
        when(workoutSessionRepository.findLatestCompletedRotationOrder(USER_ID)).thenReturn(Optional.of(5));
        when(workoutDayService.assembleLastSession(USER_ID, day1)).thenReturn(expectedLastSession);

        NextRotation result = rotationService.getNextRotation(USER_ID);

        assertNull(result.activeSession());
        assertEquals(day1, result.workoutDayLastSession().workoutDay());
    }
}
