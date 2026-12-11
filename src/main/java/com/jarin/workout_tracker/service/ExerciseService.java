package com.jarin.workout_tracker.service;

import com.jarin.workout_tracker.domain.EquipmentType;
import com.jarin.workout_tracker.domain.Exercise;
import com.jarin.workout_tracker.exception.DuplicateResourceException;
import com.jarin.workout_tracker.exception.ResourceNotFoundException;
import com.jarin.workout_tracker.repository.ExerciseRepository;
import com.jarin.workout_tracker.repository.WorkoutDayRepository;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

@Service
public class ExerciseService {

    private final WorkoutDayRepository workoutDayRepository;
    private final ExerciseRepository exerciseRepository;

    public ExerciseService(WorkoutDayRepository workoutDayRepository, ExerciseRepository exerciseRepository) {
        this.workoutDayRepository = workoutDayRepository;
        this.exerciseRepository = exerciseRepository;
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
}
