package com.jarin.workout_tracker.api.v1;

import com.jarin.workout_tracker.api.v1.dto.*;
import com.jarin.workout_tracker.domain.*;
import com.jarin.workout_tracker.service.RotationService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/api/v1/rotation")
public class RotationController {

    private final RotationService rotationService;

    public RotationController(RotationService rotationService) {
        this.rotationService = rotationService;
    }

    @GetMapping("/next")
    public NextRotationResponse getNextRotation() {
        NextRotation nextRotation = rotationService.getNextRotation();

        WorkoutSession activeSession = nextRotation.activeSession();
        ActiveSessionSummaryResponse activeSessionResponse;
        if (activeSession != null) {
            activeSessionResponse = new ActiveSessionSummaryResponse(
                    activeSession.id(),
                    activeSession.startedAt(),
                    activeSession.notes()
            );
        } else {
            activeSessionResponse = null;
        }

        WorkoutDay day = nextRotation.workoutDayLastSession().workoutDay();
        WorkoutDayResponse dayResponse = WorkoutDayResponse.from(day);

        List<ExerciseLastSessionResponse> exerciseResponses = new ArrayList<>();
        for (ExerciseLastSession exerciseLastSession : nextRotation.workoutDayLastSession()
                .exercises()) {
            ExerciseLastSessionResponse exerciseResponse = toExerciseResponse(exerciseLastSession);
            exerciseResponses.add(exerciseResponse);
        }

        return new NextRotationResponse(activeSessionResponse, dayResponse, exerciseResponses);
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