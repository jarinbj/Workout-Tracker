package com.jarin.workout_tracker.api.v1;

import com.jarin.workout_tracker.api.v1.dto.ActiveSessionSummaryResponse;
import com.jarin.workout_tracker.api.v1.dto.ExerciseLastSessionResponse;
import com.jarin.workout_tracker.api.v1.dto.NextRotationResponse;
import com.jarin.workout_tracker.api.v1.dto.WorkoutDayResponse;
import com.jarin.workout_tracker.config.UserContextInterceptor;
import com.jarin.workout_tracker.domain.NextRotation;
import com.jarin.workout_tracker.domain.WorkoutDay;
import com.jarin.workout_tracker.domain.WorkoutSession;
import com.jarin.workout_tracker.service.RotationService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/rotation")
public class RotationController {

    private final RotationService rotationService;

    public RotationController(RotationService rotationService) {
        this.rotationService = rotationService;
    }

    @GetMapping("/next")
    public NextRotationResponse getNextRotation(
            @RequestAttribute(UserContextInterceptor.USER_ID_ATTRIBUTE) Long userId
    ) {
        NextRotation nextRotation = rotationService.getNextRotation(userId);

        WorkoutSession activeSession = nextRotation.activeSession();
        ActiveSessionSummaryResponse activeSessionResponse = (activeSession != null)
                ? new ActiveSessionSummaryResponse(
                        activeSession.id(),
                        activeSession.startedAt(),
                        activeSession.notes()
                )
                : null;

        WorkoutDay day = nextRotation.workoutDayLastSession().workoutDay();
        WorkoutDayResponse dayResponse = WorkoutDayResponse.from(day);

        List<ExerciseLastSessionResponse> exerciseResponses = nextRotation.workoutDayLastSession()
                .exercises()
                .stream()
                .map(ExerciseLastSessionResponse::from)
                .toList();

        return new NextRotationResponse(activeSessionResponse, dayResponse, exerciseResponses);
    }
}
