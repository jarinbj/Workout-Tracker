package com.jarin.workout_tracker.service;

import com.jarin.workout_tracker.api.v1.dto.AbandonSessionRequest;
import com.jarin.workout_tracker.api.v1.dto.CompleteSessionRequest;
import com.jarin.workout_tracker.api.v1.dto.LogSetRequest;
import com.jarin.workout_tracker.api.v1.dto.StartSessionRequest;
import com.jarin.workout_tracker.domain.*;
import com.jarin.workout_tracker.exception.DuplicateResourceException;
import com.jarin.workout_tracker.exception.InvalidRequestException;
import com.jarin.workout_tracker.exception.InvalidSessionStateException;
import com.jarin.workout_tracker.exception.ResourceNotFoundException;
import com.jarin.workout_tracker.repository.ExerciseRepository;
import com.jarin.workout_tracker.repository.ExerciseSetRepository;
import com.jarin.workout_tracker.repository.WorkoutDayRepository;
import com.jarin.workout_tracker.repository.WorkoutSessionRepository;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.util.List;
import java.util.Optional;

@Service
public class WorkoutSessionService {
    private final WorkoutDayRepository workoutDayRepository;
    private final ExerciseRepository exerciseRepository;
    private final WorkoutSessionRepository workoutSessionRepository;
    private final ExerciseSetRepository exerciseSetRepository;

    public WorkoutSessionService(
            WorkoutDayRepository workoutDayRepository,
            ExerciseRepository exerciseRepository,
            WorkoutSessionRepository workoutSessionRepository,
            ExerciseSetRepository exerciseSetRepository
    ) {
        this.workoutDayRepository = workoutDayRepository;
        this.exerciseRepository = exerciseRepository;
        this.workoutSessionRepository = workoutSessionRepository;
        this.exerciseSetRepository = exerciseSetRepository;
    }

    @Transactional
    public WorkoutSession startSession(Long userId, StartSessionRequest request) {
        WorkoutDay workoutDay = workoutDayRepository.findByIdForUpdate(userId, request.workoutDayId())
                .filter(WorkoutDay::isActive)
                .orElseThrow(() -> new ResourceNotFoundException("Workout day not found for id: " + request.workoutDayId()));

        String notes = normalizeNotes(request.notes());
        try {
            return workoutSessionRepository.createSession(userId, workoutDay.id(), notes);
        } catch (DuplicateKeyException e) {
            throw new InvalidSessionStateException("An active workout session is already in progress.");
        }
    }

    @Transactional
    public LoggedSetResult logSet(Long userId, Long sessionId, LogSetRequest request) {
        if (request == null || !request.hasRequiredMetric()) {
            throw new InvalidRequestException("At least one of reps or durationSeconds must be provided.");
        }

        requireActiveSession(userId, sessionId);

        if (!exerciseRepository.existsActiveById(userId, request.exerciseId())) {
            throw new ResourceNotFoundException("Exercise not found for id: " + request.exerciseId());
        }

        Integer setNumber = request.setNumber();
        if (setNumber == null) {
            setNumber = exerciseSetRepository.findNextSetNumber(sessionId, request.exerciseId());
        }
        boolean isPersonalRecord = false;
        BigDecimal calculated1RM = null;
        if (request.weightLbs() != null && request.weightLbs().compareTo(BigDecimal.ZERO) > 0 && request.reps() != null) {
            Optional<BigDecimal> personalRecord = exerciseSetRepository.findRunningPrE1rm(userId, request.exerciseId());
            calculated1RM = calculateE1rm(request.weightLbs(), request.reps());
            if (personalRecord.isPresent()) {
                isPersonalRecord = calculated1RM.compareTo(personalRecord.get()) > 0;
            }
        }
        try {
            return new LoggedSetResult(
                    exerciseSetRepository.createSet(
                            sessionId,
                            request.exerciseId(),
                            setNumber,
                            request.weightLbs(),
                            request.reps(),
                            request.durationSeconds()
                    ),
                    isPersonalRecord,
                    calculated1RM
            );
        } catch (DuplicateKeyException e) {
            throw new DuplicateResourceException("duplicate set number: " + setNumber);
        }
    }

    @Transactional
    public SessionSummary completeSession(Long userId, Long sessionId, CompleteSessionRequest request) {
        String notes = null;
        boolean updateNotes = false;
        if (request != null && request.notes() != null) {
            updateNotes = true;
            notes = normalizeNotes(request.notes());
        }

        Optional<WorkoutSession> optionalSession = workoutSessionRepository.completeSession(userId, sessionId, updateNotes, notes);

        if (optionalSession.isEmpty()) {
            workoutSessionRepository.findById(userId, sessionId)
                    .orElseThrow(() -> new ResourceNotFoundException("Session not found for workout session id: " + sessionId));
            throw new InvalidSessionStateException("Session is not in progress. Cannot complete session: " + sessionId);
        }
        WorkoutSession session = optionalSession.get();
        SessionStats sessionStats = exerciseSetRepository.getSessionStats(userId, sessionId);

        long seconds = Duration.between(session.startedAt(), session.completedAt()).getSeconds();
        return new SessionSummary(
                session.id(),
                session.workoutDayId(),
                session.status(),
                session.startedAt(),
                session.completedAt(),
                session.notes(),
                seconds,
                formatSeconds(seconds),
                sessionStats.totalSets(),
                sessionStats.totalVolume()
        );
    }

    @Transactional
    public WorkoutSession abandonSession(Long userId, Long sessionId, AbandonSessionRequest request) {
        String notes = null;
        boolean updateNotes = false;
        if (request != null && request.notes() != null) {
            updateNotes = true;
            notes = normalizeNotes(request.notes());
        }

        Optional<WorkoutSession> optionalSession = workoutSessionRepository.abandonSession(userId, sessionId, updateNotes, notes);

        if (optionalSession.isEmpty()) {
            workoutSessionRepository.findById(userId, sessionId)
                    .orElseThrow(() -> new ResourceNotFoundException("Session not found for workout session id: " + sessionId));
            throw new InvalidSessionStateException("Session is not in progress. Cannot abandon session: " + sessionId);
        }

        return optionalSession.get();
    }

    @Transactional(readOnly = true)
    public SessionDetail getSessionDetail(Long userId, Long sessionId) {
        SessionHeader header = workoutSessionRepository.findByIdWithWorkoutDay(userId, sessionId)
                .orElseThrow(() -> new ResourceNotFoundException("Session not found for workout session id: " + sessionId));

        List<SessionSetDetail> sets = exerciseSetRepository.findSetsBySessionId(userId, sessionId);
        return SessionDetail.from(header, sets);
    }

    @Transactional
    public void deleteSet(Long userId, Long sessionId, Long setId) {
        WorkoutSession session = workoutSessionRepository.findByIdForUpdate(userId, sessionId)
                .orElseThrow(() -> new ResourceNotFoundException("Session not found for workout session id: " + sessionId));

        if (!SessionStatus.IN_PROGRESS.equals(session.status())) {
            throw new InvalidSessionStateException("Session is not in progress. Cannot delete set from session: " + sessionId);
        }

        int deletedRows = exerciseSetRepository.deleteByIdAndSessionId(userId, sessionId, setId);
        if (deletedRows == 0) {
            throw new ResourceNotFoundException("Set not found for id: " + setId + " in session: " + sessionId);
        }
    }

    private void requireActiveSession(Long userId, Long sessionId) {
        Optional<WorkoutSession> byIdOptional = workoutSessionRepository.findByIdForUpdate(userId, sessionId);

        if (byIdOptional.isEmpty()) {
            throw new ResourceNotFoundException("Session not found for workout session id: " + sessionId);
        }

        WorkoutSession byId = byIdOptional.get();

        if (!SessionStatus.IN_PROGRESS.equals(byId.status())) {
            throw new InvalidSessionStateException("Session is not in progress. Cannot log set. SessionId: " + sessionId);
        }
    }

    // match Postgres logic from repository: weight * (30 + reps) / 30
    private BigDecimal calculateE1rm(BigDecimal weightLbs, int reps) {
        if (reps == 1) {
            return weightLbs.setScale(2, RoundingMode.HALF_UP);
        }

        return weightLbs
                .multiply(BigDecimal.valueOf(30L + reps))
                .divide(BigDecimal.valueOf(30), 2, RoundingMode.HALF_UP);
    }

    private String formatSeconds(long totalSeconds) {
        Duration duration = Duration.ofSeconds(totalSeconds);
        long hours = duration.toHours();
        int minutes = duration.toMinutesPart();
        int seconds = duration.toSecondsPart();
        return String.format("%02d:%02d:%02d", hours, minutes, seconds);
    }

    private String normalizeNotes(String notes) {
        String normalizedNotes = (notes == null) ? null : notes.trim();

        if (normalizedNotes != null && normalizedNotes.isBlank()) {
            normalizedNotes = null;
        }
        return normalizedNotes;
    }
}
