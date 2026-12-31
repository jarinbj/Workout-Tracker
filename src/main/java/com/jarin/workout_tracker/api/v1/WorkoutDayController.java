package com.jarin.workout_tracker.api.v1;

import com.jarin.workout_tracker.api.v1.dto.CreateWorkoutDayRequest;
import com.jarin.workout_tracker.api.v1.dto.ExerciseLastSessionResponse;
import com.jarin.workout_tracker.api.v1.dto.UpdateWorkoutDayRequest;
import com.jarin.workout_tracker.api.v1.dto.WorkoutDayLastSessionResponse;
import com.jarin.workout_tracker.api.v1.dto.WorkoutDayResponse;
import com.jarin.workout_tracker.config.UserContextInterceptor;
import com.jarin.workout_tracker.domain.WorkoutDay;
import com.jarin.workout_tracker.domain.WorkoutDayLastSession;
import com.jarin.workout_tracker.service.WorkoutDayService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/api/v1/workout-days")
public class WorkoutDayController {
    private final WorkoutDayService workoutDayService;

    public WorkoutDayController(WorkoutDayService workoutDayService) {
        this.workoutDayService = workoutDayService;
    }

    @GetMapping
    public List<WorkoutDayResponse> getWorkoutDays(
            @RequestAttribute(UserContextInterceptor.USER_ID_ATTRIBUTE) Long userId,
            @RequestParam(defaultValue = "false") boolean includeArchived
    ) {
        return workoutDayService.getWorkoutDays(userId, includeArchived).stream()
                .map(WorkoutDayResponse::from)
                .toList();
    }

    @PostMapping
    public ResponseEntity<WorkoutDayResponse> createWorkoutDay(
            @RequestAttribute(UserContextInterceptor.USER_ID_ATTRIBUTE) Long userId,
            @Valid @RequestBody CreateWorkoutDayRequest request
    ) {
        WorkoutDay created = workoutDayService.createWorkoutDay(userId, request.name(), request.rotationOrder());
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(WorkoutDayResponse.from(created));
    }

    @PatchMapping("/{id}")
    public WorkoutDayResponse updateWorkoutDay(
            @RequestAttribute(UserContextInterceptor.USER_ID_ATTRIBUTE) Long userId,
            @PathVariable Long id,
            @Valid @RequestBody UpdateWorkoutDayRequest request
    ) {
        return WorkoutDayResponse.from(workoutDayService.updateWorkoutDay(userId, id, request));
    }

    @GetMapping("/{id}/last-session")
    public WorkoutDayLastSessionResponse getLastSession(
            @RequestAttribute(UserContextInterceptor.USER_ID_ATTRIBUTE) Long userId,
            @PathVariable Long id
    ) {
        WorkoutDayLastSession lastSession = workoutDayService.getLastSessionForWorkoutDay(userId, id);

        WorkoutDay day = lastSession.workoutDay();
        WorkoutDayResponse dayResponse = WorkoutDayResponse.from(day);

        List<ExerciseLastSessionResponse> exerciseResponses = lastSession.exercises().stream()
                .map(ExerciseLastSessionResponse::from)
                .toList();

        return new WorkoutDayLastSessionResponse(dayResponse, exerciseResponses);
    }
}
