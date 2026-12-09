package com.jarin.workout_tracker.api.v1;

import com.jarin.workout_tracker.api.v1.dto.WorkoutDayResponse;
import com.jarin.workout_tracker.service.WorkoutDayService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/workout-days")
public class WorkoutDayController {
    private final WorkoutDayService workoutDayService;

    public WorkoutDayController(WorkoutDayService workoutDayService) {
        this.workoutDayService = workoutDayService;
    }

    @GetMapping
    public List<WorkoutDayResponse> getWorkoutDays()
    {
        return workoutDayService.getActiveWorkoutDays().stream().map(WorkoutDayResponse::from).toList();
    }
}
