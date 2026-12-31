package com.jarin.workout_tracker.service;

import com.jarin.workout_tracker.api.v1.dto.UpdateWorkoutDayRequest;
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

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class WorkoutDayService {
    private final WorkoutDayRepository workoutDayRepository;
    private final ExerciseRepository exerciseRepository;
    private final ExerciseSetRepository exerciseSetRepository;
    private final WorkoutSessionRepository workoutSessionRepository;

    public WorkoutDayService(
            WorkoutDayRepository workoutDayRepository,
            ExerciseRepository exerciseRepository,
            ExerciseSetRepository exerciseSetRepository,
            WorkoutSessionRepository workoutSessionRepository
    ) {
        this.workoutDayRepository = workoutDayRepository;
        this.exerciseRepository = exerciseRepository;
        this.exerciseSetRepository = exerciseSetRepository;
        this.workoutSessionRepository = workoutSessionRepository;
    }

    @Transactional(readOnly = true)
    public List<WorkoutDay> getWorkoutDays(Long userId, boolean includeArchived) {
        if (includeArchived) {
            return workoutDayRepository.findAll(userId);
        }
        return workoutDayRepository.findAllActive(userId);
    }

    public WorkoutDay createWorkoutDay(Long userId, String name, int rotationOrder) {
        if (name == null || name.isBlank()) {
            throw new InvalidRequestException("Workout day name must not be blank.");
        }
        if (rotationOrder <= 0) {
            throw new InvalidRequestException("Rotation order must be positive.");
        }
        String trimmedName = name.trim();
        try {
            return workoutDayRepository.createWorkoutDay(userId, trimmedName, rotationOrder);
        } catch (DuplicateKeyException e) {
            throw new DuplicateResourceException(
                    "Workout day '" + trimmedName + "' or rotation order " + rotationOrder + " already exists."
            );
        }
    }

    @Transactional
    public WorkoutDay updateWorkoutDay(Long userId, Long id, UpdateWorkoutDayRequest request) {
        if (request == null || !request.hasAnyField()) {
            throw new InvalidRequestException("At least one field must be provided to update a workout day.");
        }

        WorkoutDay existing = workoutDayRepository.findByIdForUpdate(userId, id)
                .orElseThrow(() -> new ResourceNotFoundException("Workout day not found for id: " + id));

        if (Boolean.FALSE.equals(request.isActive())
                && workoutSessionRepository.existsActiveSessionForWorkoutDay(userId, id)) {
            throw new InvalidSessionStateException(
                    "Cannot archive workout day while an active session is in progress for this day."
            );
        }

        String targetName = existing.name();
        if (request.name() != null) {
            targetName = request.name().trim();
            if (targetName.isEmpty()) {
                throw new InvalidRequestException("Workout day name must not be blank.");
            }
        }

        int targetRotationOrder = existing.rotationOrder();
        if (request.rotationOrder() != null) {
            if (request.rotationOrder() <= 0) {
                throw new InvalidRequestException("Rotation order must be positive.");
            }
            targetRotationOrder = request.rotationOrder();
        }

        boolean targetIsActive = (request.isActive() != null) ? request.isActive() : existing.isActive();

        try {
            return workoutDayRepository.updateWorkoutDay(userId, id, targetName, targetRotationOrder, targetIsActive);
        } catch (DuplicateKeyException e) {
            throw new DuplicateResourceException(
                    "Workout day '" + targetName + "' or rotation order " + targetRotationOrder + " already exists."
            );
        }
    }

    @Transactional(readOnly = true)
    public WorkoutDayLastSession getLastSessionForWorkoutDay(Long userId, Long workoutDayId) {
        WorkoutDay activeById = workoutDayRepository.findActiveById(userId, workoutDayId)
                .orElseThrow(() -> new ResourceNotFoundException("Could not find workout day for id: " + workoutDayId));
        return assembleLastSession(userId, activeById);
    }

    WorkoutDayLastSession assembleLastSession(Long userId, WorkoutDay workoutDay) {
        List<Exercise> allActiveByWorkoutDayId = exerciseRepository.findAllActiveByWorkoutDayId(userId, workoutDay.id());

        Map<Long, List<LastCompletedExerciseSet>> setsByExerciseId = new HashMap<>();
        for (LastCompletedExerciseSet lastCompletedExerciseSet : exerciseSetRepository
                .findLastCompletedSetsForWorkoutDay(userId, workoutDay.id())) {
            setsByExerciseId.computeIfAbsent(lastCompletedExerciseSet.exerciseId(), _ -> new ArrayList<>())
                    .add(lastCompletedExerciseSet);
        }

        List<ExerciseLastSession> lastSessions = new ArrayList<>();
        for (Exercise exercise : allActiveByWorkoutDayId) {
            List<LastCompletedExerciseSet> sets = setsByExerciseId.getOrDefault(exercise.id(), List.of());

            Long lastSessionId = null;
            Instant lastPerformedAt = null;
            if (!sets.isEmpty()) {
                lastSessionId = sets.getFirst().sessionId();
                lastPerformedAt = sets.getFirst().completedAt();
            }
            lastSessions.add(new ExerciseLastSession(exercise, lastSessionId, lastPerformedAt, sets));
        }

        return new WorkoutDayLastSession(workoutDay, lastSessions);
    }
}
