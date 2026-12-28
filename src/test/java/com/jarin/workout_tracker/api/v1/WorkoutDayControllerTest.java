package com.jarin.workout_tracker.api.v1;

import com.jarin.workout_tracker.domain.EquipmentType;
import com.jarin.workout_tracker.domain.Exercise;
import com.jarin.workout_tracker.domain.ExerciseLastSession;
import com.jarin.workout_tracker.domain.LastCompletedExerciseSet;
import com.jarin.workout_tracker.domain.WorkoutDay;
import com.jarin.workout_tracker.domain.WorkoutDayLastSession;
import com.jarin.workout_tracker.exception.DuplicateResourceException;
import com.jarin.workout_tracker.exception.GlobalExceptionHandler;
import com.jarin.workout_tracker.service.WorkoutDayService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.endsWith;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(WorkoutDayController.class)
@Import(GlobalExceptionHandler.class)
class WorkoutDayControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private WorkoutDayService workoutDayService;

    @Test
    void createWorkoutDay_returnsCreatedWithLocationAndBody() throws Exception {
        WorkoutDay created = new WorkoutDay(6L, "Arms & Abs", 6, true);
        when(workoutDayService.createWorkoutDay("Arms & Abs", 6)).thenReturn(created);

        mockMvc.perform(post("/api/v1/workout-days")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Arms & Abs",
                                  "rotationOrder": 6
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/api/v1/workout-days/6")))
                .andExpect(jsonPath("$.id").value(6))
                .andExpect(jsonPath("$.name").value("Arms & Abs"))
                .andExpect(jsonPath("$.rotationOrder").value(6));

        verify(workoutDayService).createWorkoutDay("Arms & Abs", 6);
    }

    @Test
    void createWorkoutDay_returnsBadRequestForBlankNameAndNonPositiveRotationOrder() throws Exception {
        mockMvc.perform(post("/api/v1/workout-days")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "   ",
                                  "rotationOrder": 0
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Validation Failed"))
                .andExpect(jsonPath("$.errors.name").exists())
                .andExpect(jsonPath("$.errors.rotationOrder").exists());

        verifyNoInteractions(workoutDayService);
    }

    @Test
    void createWorkoutDay_returnsBadRequestForOversizedNameAndMissingRotationOrder() throws Exception {
        String oversizedName = "a".repeat(101);
        mockMvc.perform(post("/api/v1/workout-days")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + oversizedName + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Validation Failed"))
                .andExpect(jsonPath("$.errors.name").exists())
                .andExpect(jsonPath("$.errors.rotationOrder").exists());

        verifyNoInteractions(workoutDayService);
    }

    @Test
    void createWorkoutDay_returnsConflictOnDuplicateResource() throws Exception {
        when(workoutDayService.createWorkoutDay("Chest & Triceps", 1))
                .thenThrow(new DuplicateResourceException("Workout day already exists"));

        mockMvc.perform(post("/api/v1/workout-days")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Chest & Triceps",
                                  "rotationOrder": 1
                                }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Conflict"))
                .andExpect(jsonPath("$.detail").value("Workout day already exists"));

        verify(workoutDayService).createWorkoutDay("Chest & Triceps", 1);
    }

    @Test
    void getLastSession_mapsExercisesViaSharedFactory() throws Exception {
        WorkoutDay day = new WorkoutDay(1L, "Chest & Triceps", 1, true);
        Exercise exercise = new Exercise(10L, 1L, "Chest Press", "Chest", EquipmentType.MACHINE, "Seat 4", true);
        Instant completedAt = Instant.parse("2026-12-10T19:15:00Z");
        LastCompletedExerciseSet set = new LastCompletedExerciseSet(10L, 99L, completedAt, 1, new BigDecimal("130.00"), 10, null);
        WorkoutDayLastSession lastSession = new WorkoutDayLastSession(
                day,
                List.of(new ExerciseLastSession(exercise, 99L, completedAt, List.of(set)))
        );

        when(workoutDayService.getLastSessionForWorkoutDay(1L)).thenReturn(lastSession);

        mockMvc.perform(get("/api/v1/workout-days/1/last-session"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.workoutDay.id").value(1))
                .andExpect(jsonPath("$.exercises[0].id").value(10))
                .andExpect(jsonPath("$.exercises[0].lastSessionId").value(99))
                .andExpect(jsonPath("$.exercises[0].sets[0].weightLbs").value(130.00));

        verify(workoutDayService).getLastSessionForWorkoutDay(1L);
    }

    @Test
    void unknownRoute_returnsNotFoundProblemDetail() throws Exception {
        mockMvc.perform(get("/api/v1/does-not-exist"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Not Found"))
                .andExpect(jsonPath("$.status").value(404));

        verifyNoInteractions(workoutDayService);
    }

    @Test
    void unsupportedHttpMethod_returnsMethodNotAllowedProblemDetailWithAllowHeader() throws Exception {
        mockMvc.perform(delete("/api/v1/workout-days"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(header().string("Allow", containsString("GET")))
                .andExpect(header().string("Allow", containsString("POST")))
                .andExpect(jsonPath("$.title").value("Method Not Allowed"))
                .andExpect(jsonPath("$.status").value(405));

        verifyNoInteractions(workoutDayService);
    }
}
