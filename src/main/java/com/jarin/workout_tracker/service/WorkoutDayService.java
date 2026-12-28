package com.jarin.workout_tracker.service;

import com.jarin.workout_tracker.domain.*;
import com.jarin.workout_tracker.exception.DuplicateResourceException;
import com.jarin.workout_tracker.exception.ResourceNotFoundException;
import com.jarin.workout_tracker.repository.ExerciseRepository;
import com.jarin.workout_tracker.repository.ExerciseSetRepository;
import com.jarin.workout_tracker.repository.WorkoutDayRepository;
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

    public WorkoutDayService(WorkoutDayRepository workoutDayRepository,ExerciseRepository exerciseRepository,ExerciseSetRepository exerciseSetRepository) {
        this.workoutDayRepository = workoutDayRepository;
        this.exerciseRepository = exerciseRepository;
        this.exerciseSetRepository = exerciseSetRepository;
    }

    public List<WorkoutDay> getActiveWorkoutDays() {
        return workoutDayRepository.findAllActive();
    }

    public WorkoutDay createWorkoutDay(String name, int rotationOrder) {
        String trimmedName = name.trim();
        try {
            return workoutDayRepository.createWorkoutDay(trimmedName, rotationOrder);
        } catch (DuplicateKeyException e) {
            throw new DuplicateResourceException(
                    "Workout day '" + trimmedName + "' or rotation order " + rotationOrder + " already exists."
            );
        }
    }

    @Transactional(readOnly = true)
    public WorkoutDayLastSession getLastSessionForWorkoutDay(Long workoutDayId)
    {
        WorkoutDay activeById = workoutDayRepository.findActiveById(workoutDayId).orElseThrow(() -> new ResourceNotFoundException("Could not find workout day for id: " + workoutDayId));
        return assembleLastSession(activeById);
    }

    WorkoutDayLastSession assembleLastSession(WorkoutDay workoutDay)
    {
        List<Exercise> allActiveByWorkoutDayId = exerciseRepository.findAllActiveByWorkoutDayId(workoutDay.id());

        Map<Long, List<LastCompletedExerciseSet>> setsByExerciseId = new HashMap<>();
        for (LastCompletedExerciseSet lastCompletedExerciseSet : exerciseSetRepository
                .findLastCompletedSetsForWorkoutDay(workoutDay.id())) {
            setsByExerciseId.computeIfAbsent(lastCompletedExerciseSet.exerciseId(), _ -> new ArrayList<>()).add(lastCompletedExerciseSet);
        }

        List<ExerciseLastSession> lastSessions = new ArrayList<>();
        for(Exercise exercise : allActiveByWorkoutDayId)
        {
            List<LastCompletedExerciseSet> sets = setsByExerciseId.getOrDefault(exercise.id(), List.of());

            Long lastSessionId = null;
            Instant lastPerformedAt = null;
            if(!sets.isEmpty())
            {
                lastSessionId = sets.getFirst().sessionId();
                lastPerformedAt = sets.getFirst().completedAt();
            }
            lastSessions.add(new ExerciseLastSession(exercise, lastSessionId, lastPerformedAt, sets));
        }

        return new WorkoutDayLastSession(workoutDay, lastSessions);
    }
}
