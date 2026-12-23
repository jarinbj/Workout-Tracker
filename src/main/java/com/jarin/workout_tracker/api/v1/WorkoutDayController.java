package com.jarin.workout_tracker.api.v1;

import com.jarin.workout_tracker.api.v1.dto.ExerciseLastSessionResponse;
import com.jarin.workout_tracker.api.v1.dto.LastSessionSetResponse;
import com.jarin.workout_tracker.api.v1.dto.WorkoutDayLastSessionResponse;
import com.jarin.workout_tracker.api.v1.dto.WorkoutDayResponse;
import com.jarin.workout_tracker.domain.*;
import com.jarin.workout_tracker.service.WorkoutDayService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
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

    @GetMapping("/{id}/last-session")
    public WorkoutDayLastSessionResponse getLastSession(@PathVariable Long id) {
        WorkoutDayLastSession lastSession = workoutDayService.getLastSessionForWorkoutDay(id);

        WorkoutDay day = lastSession.workoutDay();
        WorkoutDayResponse dayResponse = WorkoutDayResponse.from(day);

        List<ExerciseLastSessionResponse> exerciseResponses = new ArrayList<>();
        for (ExerciseLastSession exerciseLastSession : lastSession.exercises()) {
            ExerciseLastSessionResponse exerciseResponse = toExerciseResponse(exerciseLastSession);
            exerciseResponses.add(exerciseResponse);
        }

        return new WorkoutDayLastSessionResponse(dayResponse, exerciseResponses);
    }

    private ExerciseLastSessionResponse toExerciseResponse(ExerciseLastSession item) {
        Exercise exercise = item.exercise();
        List<LastSessionSetResponse> setResponses = new ArrayList<>();
        for (LastCompletedExerciseSet set : item.sets()) {
            LastSessionSetResponse lastSessionSetResponse = new LastSessionSetResponse(
                    set.setNumber(),
                    set.weightLbs(),
                    set.reps(),
                    set.durationSeconds()
            );
            setResponses.add(lastSessionSetResponse);
        }

        return new ExerciseLastSessionResponse(
                exercise.id(),
                exercise.name(),
                exercise.muscleGroup(),
                exercise.equipmentType(),
                exercise.defaultNotes(),
                item.lastSessionId(),
                item.lastPerformedAt(),
                setResponses
        );
    }
}
