package com.jarin.workout_tracker.api.v1;

import com.jarin.workout_tracker.api.v1.dto.*;
import com.jarin.workout_tracker.domain.LoggedSetResult;
import com.jarin.workout_tracker.domain.SessionDetail;
import com.jarin.workout_tracker.domain.SessionSummary;
import com.jarin.workout_tracker.domain.WorkoutSession;
import com.jarin.workout_tracker.service.WorkoutSessionService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;

@RestController
@RequestMapping("/api/v1/sessions")
public class WorkoutSessionController {

    private final WorkoutSessionService workoutSessionService;

    public WorkoutSessionController(WorkoutSessionService workoutSessionService) {
        this.workoutSessionService = workoutSessionService;
    }

    @GetMapping("/{sessionId}")
    public SessionDetailResponse getSessionDetail(@PathVariable Long sessionId) {
        SessionDetail detail = workoutSessionService.getSessionDetail(sessionId);
        return SessionDetailResponse.from(detail);
    }

    @PostMapping
    public ResponseEntity<SessionResponse> startSession(
            @Valid @RequestBody StartSessionRequest request
    ) {
        WorkoutSession session = workoutSessionService.startSession(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(session.id()).toUri();
        return ResponseEntity.created(location).body(SessionResponse.from(session));
    }

    @PostMapping("/{sessionId}/sets")
    public ResponseEntity<ExerciseSetResponse> logSet(
            @PathVariable Long sessionId,
            @Valid @RequestBody LogSetRequest request
    ) {
        LoggedSetResult loggedSetResult = workoutSessionService.logSet(sessionId, request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{setId}").buildAndExpand(loggedSetResult.set().id()).toUri();
        return ResponseEntity.created(location).body(ExerciseSetResponse.from(loggedSetResult));
    }

    @DeleteMapping("/{sessionId}/sets/{setId}")
    public ResponseEntity<Void> deleteSet(
            @PathVariable Long sessionId,
            @PathVariable Long setId
    ) {
        workoutSessionService.deleteSet(sessionId, setId);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{sessionId}/complete")
    public ResponseEntity<SessionSummaryResponse> completeSession(
            @PathVariable Long sessionId,
            @RequestBody(required = false) CompleteSessionRequest request
    ) {
        SessionSummary sessionSummary = workoutSessionService.completeSession(sessionId, request);
        return ResponseEntity.ok().body(SessionSummaryResponse.from(sessionSummary));
    }

    @PatchMapping("/{sessionId}/abandon")
    public ResponseEntity<SessionResponse> abandonSession(
            @PathVariable Long sessionId,
            @RequestBody(required = false) AbandonSessionRequest request
    ) {
        WorkoutSession abandoned = workoutSessionService.abandonSession(sessionId, request);
        return ResponseEntity.ok(SessionResponse.from(abandoned));
    }
}