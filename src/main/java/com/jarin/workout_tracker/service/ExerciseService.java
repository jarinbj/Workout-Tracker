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

    public Exercise createExercise(            Long workoutDayId,
                                               String name,
                                               String muscleGroup,
                                               EquipmentType equipmentType,
                                               String defaultNotes)
    {
        name = (name == null) ? null : name.trim();
        muscleGroup = (muscleGroup == null) ? null : muscleGroup.trim();
        defaultNotes = (defaultNotes == null) ? null : defaultNotes.trim();

        if(name != null && name.isBlank())
        {
            name = null;
        }
        if(muscleGroup != null && muscleGroup.isBlank())
        {
            muscleGroup = null;
        }
        if(defaultNotes != null && defaultNotes.isBlank())
        {
            defaultNotes = null;
        }

        if(!workoutDayRepository.existsActiveById(workoutDayId))
        {
            throw new ResourceNotFoundException("workout day not found for id: " + workoutDayId);
        }
        try {
            return exerciseRepository.createExercise(workoutDayId, name, muscleGroup, equipmentType, defaultNotes);
        } catch (DuplicateKeyException e) {
            throw new DuplicateResourceException("Exercise " + name + " already exists for workout day id: " + workoutDayId);
        }
    }

    @Transactional(readOnly = true)
    public ExerciseHistory getExerciseHistory(Long exerciseId) {
        Exercise exercise = exerciseRepository.findActiveById(exerciseId)
                .orElseThrow(() -> new ResourceNotFoundException("Exercise not found for id: " + exerciseId));

        List<ExerciseHistoryEntry> entries = exerciseSetRepository.findExerciseHistory(exerciseId);
        return new ExerciseHistory(exercise, entries);
    }

    @Transactional(readOnly = true)
    public List<ExerciseCatalogItem> listActiveExercises() {
        return exerciseRepository.findAllActiveWithWorkoutDay();
    }
}
