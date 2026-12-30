package com.jarin.workout_tracker.api.v1;

import com.jarin.workout_tracker.api.v1.dto.CreateExerciseRequest;
import com.jarin.workout_tracker.api.v1.dto.ExerciseCatalogItemResponse;
import com.jarin.workout_tracker.api.v1.dto.ExerciseHistoryResponse;
import com.jarin.workout_tracker.api.v1.dto.ExerciseResponse;
import com.jarin.workout_tracker.api.v1.dto.UpdateExerciseRequest;
import com.jarin.workout_tracker.domain.Exercise;
import com.jarin.workout_tracker.service.ExerciseService;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/api/v1/exercises")
public class ExerciseController {

    private final ExerciseService exerciseService;

    public ExerciseController(ExerciseService exerciseService) {
        this.exerciseService = exerciseService;
    }

    @GetMapping
    public List<ExerciseCatalogItemResponse> listActiveExercises() {
        return exerciseService.listActiveExercises().stream()
                .map(ExerciseCatalogItemResponse::from)
                .toList();
    }

    @PostMapping
    public ResponseEntity<ExerciseResponse> createExercise(@Valid @RequestBody CreateExerciseRequest createExerciseRequest)
    {
        Exercise exercise = exerciseService.createExercise(createExerciseRequest.workoutDayId(), createExerciseRequest.name(),
                createExerciseRequest.muscleGroup(), createExerciseRequest.equipmentType(), createExerciseRequest.defaultNotes());

        URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(exercise.id()).toUri();

        return ResponseEntity.created(location).body(ExerciseResponse.from(exercise));
    }

    @PatchMapping("/{id}")
    public ExerciseResponse updateExercise(
            @PathVariable Long id,
            @Valid @RequestBody UpdateExerciseRequest request
    ) {
        return ExerciseResponse.from(exerciseService.updateExercise(id, request));
    }

    @GetMapping("/{id}/history")
    public ExerciseHistoryResponse getExerciseHistory(@PathVariable Long id) {
        return ExerciseHistoryResponse.from(exerciseService.getExerciseHistory(id));
    }
}
