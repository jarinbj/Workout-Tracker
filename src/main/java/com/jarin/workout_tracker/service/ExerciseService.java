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
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class ExerciseService {

    private final WorkoutDayRepository workoutDayRepository;
    private final ExerciseRepository exerciseRepository;
    private final ExerciseSetRepository exerciseSetRepository;

    public ExerciseService(
            WorkoutDayRepository workoutDayRepository,
            ExerciseRepository exerciseRepository,
            ExerciseSetRepository exerciseSetRepository
    ) {
        this.workoutDayRepository = workoutDayRepository;
        this.exerciseRepository = exerciseRepository;
        this.exerciseSetRepository = exerciseSetRepository;
    }

    @Transactional
    public Exercise createExercise(
            Long userId,
            Long workoutDayId,
            String name,
            String muscleGroup,
            EquipmentType equipmentType,
            String defaultNotes
    ) {
        if (workoutDayId == null || workoutDayId <= 0) {
            throw new InvalidRequestException("Workout day id must be positive.");
        }
        String normalizedName = requireNonBlank(name, "Exercise name");
        String normalizedMuscleGroup = requireNonBlank(muscleGroup, "Muscle group");
        if (equipmentType == null) {
            throw new InvalidRequestException("Equipment type must not be null.");
        }
        String normalizedNotes = normalizeOptionalNotes(defaultNotes);

        WorkoutDay workoutDay = workoutDayRepository.findByIdForShare(userId, workoutDayId)
                .filter(WorkoutDay::isActive)
                .orElseThrow(() -> new ResourceNotFoundException("Workout day not found for id: " + workoutDayId));
        try {
            return exerciseRepository.createExercise(
                    userId,
                    workoutDay.id(),
                    normalizedName,
                    normalizedMuscleGroup,
                    equipmentType,
                    normalizedNotes
            );
        } catch (DuplicateKeyException e) {
            throw new DuplicateResourceException("Exercise " + normalizedName + " already exists for workout day id: " + workoutDayId);
        }
    }

    @Transactional
    public Exercise updateExercise(Long userId, Long id, UpdateExerciseRequest request) {
        if (request == null || !request.hasAnyField()) {
            throw new InvalidRequestException("At least one field must be provided to update an exercise.");
        }
        if (request.workoutDayId() != null && request.workoutDayId() <= 0) {
            throw new InvalidRequestException("Workout day id must be positive.");
        }

        Exercise existing = exerciseRepository.findByIdForUpdate(userId, id)
                .orElseThrow(() -> new ResourceNotFoundException("Exercise not found for id: " + id));

        Long targetWorkoutDayId = existing.workoutDayId();
        boolean movingWorkoutDay = request.workoutDayId() != null
                && !request.workoutDayId().equals(existing.workoutDayId());

        if (movingWorkoutDay) {
            WorkoutDay targetDay = workoutDayRepository.findByIdForShare(userId, request.workoutDayId())
                    .filter(WorkoutDay::isActive)
                    .orElseThrow(() -> new ResourceNotFoundException("Workout day not found for id: " + request.workoutDayId()));
            targetWorkoutDayId = targetDay.id();
        } else if (Boolean.TRUE.equals(request.isActive())) {
            boolean parentDayActive = workoutDayRepository.findByIdForShare(userId, existing.workoutDayId())
                    .map(WorkoutDay::isActive)
                    .orElse(false);
            if (!parentDayActive) {
                throw new ResourceConflictException(
                        "Cannot reactivate exercise while its workout day (" + existing.workoutDayId() + ") is archived."
                );
            }
        }

        String targetName = normalizeRequiredField(request.name(), existing.name(), "Exercise name");
        String targetMuscleGroup = normalizeRequiredField(request.muscleGroup(), existing.muscleGroup(), "Muscle group");
        EquipmentType targetEquipmentType = (request.equipmentType() != null)
                ? request.equipmentType()
                : existing.equipmentType();
        String targetDefaultNotes = (request.defaultNotes() != null)
                ? normalizeOptionalNotes(request.defaultNotes())
                : existing.defaultNotes();
        boolean targetIsActive = (request.isActive() != null)
                ? request.isActive()
                : existing.isActive();

        try {
            return exerciseRepository.updateExercise(
                    userId,
                    id,
                    targetWorkoutDayId,
                    targetName,
                    targetMuscleGroup,
                    targetEquipmentType,
                    targetDefaultNotes,
                    targetIsActive
            );
        } catch (DuplicateKeyException e) {
            throw new DuplicateResourceException(
                    "Exercise '" + targetName + "' already exists for workout day id: " + targetWorkoutDayId
            );
        }
    }

    @Transactional(readOnly = true)
    public ExerciseHistory getExerciseHistory(Long userId, Long exerciseId) {
        Exercise exercise = exerciseRepository.findActiveById(userId, exerciseId)
                .orElseThrow(() -> new ResourceNotFoundException("Exercise not found for id: " + exerciseId));

        List<ExerciseHistoryEntry> entries = exerciseSetRepository.findExerciseHistory(userId, exerciseId);
        return new ExerciseHistory(exercise, entries);
    }

    @Transactional(readOnly = true)
    public List<ExerciseCatalogItem> listExercises(Long userId, boolean includeArchived) {
        if (includeArchived) {
            return exerciseRepository.findAllWithWorkoutDay(userId);
        }
        return exerciseRepository.findAllActiveWithWorkoutDay(userId);
    }

    private String requireNonBlank(String value, String fieldLabel) {
        if (value == null || value.isBlank()) {
            throw new InvalidRequestException(fieldLabel + " must not be blank.");
        }
        return value.trim();
    }

    private String normalizeRequiredField(String incoming, String existing, String fieldLabel) {
        if (incoming == null) {
            return existing;
        }
        return requireNonBlank(incoming, fieldLabel);
    }

    private String normalizeOptionalNotes(String notes) {
        if (notes == null) {
            return null;
        }
        String trimmed = notes.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
