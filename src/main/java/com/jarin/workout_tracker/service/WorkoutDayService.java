package com.jarin.workout_tracker.service;

import com.jarin.workout_tracker.domain.WorkoutDay;
import com.jarin.workout_tracker.repository.WorkoutDayRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class WorkoutDayService {
    private final WorkoutDayRepository workoutDayRepository;

    public WorkoutDayService(WorkoutDayRepository workoutDayRepository) {
        this.workoutDayRepository = workoutDayRepository;
    }

    public List<WorkoutDay> getActiveWorkoutDays() {
        return workoutDayRepository.findAllActive();
    }
}
