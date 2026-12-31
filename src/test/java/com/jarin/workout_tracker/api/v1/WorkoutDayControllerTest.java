package com.jarin.workout_tracker.api.v1;

import com.jarin.workout_tracker.api.v1.dto.UpdateWorkoutDayRequest;
import com.jarin.workout_tracker.config.UserContextInterceptor;
import com.jarin.workout_tracker.domain.EquipmentType;
import com.jarin.workout_tracker.domain.Exercise;
import com.jarin.workout_tracker.domain.ExerciseLastSession;
import com.jarin.workout_tracker.domain.LastCompletedExerciseSet;
import com.jarin.workout_tracker.domain.WorkoutDay;
import com.jarin.workout_tracker.domain.WorkoutDayLastSession;
import com.jarin.workout_tracker.exception.DuplicateResourceException;
import com.jarin.workout_tracker.exception.GlobalExceptionHandler;
import com.jarin.workout_tracker.exception.InvalidRequestException;
import com.jarin.workout_tracker.exception.InvalidSessionStateException;
import com.jarin.workout_tracker.exception.ResourceNotFoundException;
import com.jarin.workout_tracker.service.UserService;
import com.jarin.workout_tracker.service.WorkoutDayService;
import org.junit.jupiter.api.BeforeEach;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(WorkoutDayController.class)
@Import(GlobalExceptionHandler.class)
class WorkoutDayControllerTest {

    private static final Long USER_ID = 1L;
    private static final String USER_HEADER = UserContextInterceptor.USER_ID_HEADER;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private WorkoutDayService workoutDayService;

    @MockitoBean
    private UserService userService;

    @BeforeEach
    void setUpUser() {
        when(userService.existsById(USER_ID)).thenReturn(true);
    }

    @Test
    void getWorkoutDays_defaultReturnsActiveDaysOnly() throws Exception {
        when(workoutDayService.getWorkoutDays(USER_ID, false)).thenReturn(List.of(
                new WorkoutDay(1L, "Chest & Triceps", 1, true),
                new WorkoutDay(2L, "Back & Biceps", 2, true)
        ));

        mockMvc.perform(get("/api/v1/workout-days")
                        .header(USER_HEADER, "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].name").value("Chest & Triceps"))
                .andExpect(jsonPath("$[0].rotationOrder").value(1))
                .andExpect(jsonPath("$[0].isActive").value(true))
                .andExpect(jsonPath("$[1].id").value(2))
                .andExpect(jsonPath("$[1].isActive").value(true));

        verify(workoutDayService).getWorkoutDays(USER_ID, false);
    }

    @Test
    void getWorkoutDays_includeArchivedTrue_returnsActiveAndArchivedDays() throws Exception {
        when(workoutDayService.getWorkoutDays(USER_ID, true)).thenReturn(List.of(
                new WorkoutDay(1L, "Chest & Triceps", 1, true),
                new WorkoutDay(5L, "Cardio & Core", 5, false)
        ));

        mockMvc.perform(get("/api/v1/workout-days")
                        .param("includeArchived", "true")
                        .header(USER_HEADER, "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].isActive").value(true))
                .andExpect(jsonPath("$[1].id").value(5))
                .andExpect(jsonPath("$[1].name").value("Cardio & Core"))
                .andExpect(jsonPath("$[1].isActive").value(false));

        verify(workoutDayService).getWorkoutDays(USER_ID, true);
    }

    @Test
    void getWorkoutDays_invalidIncludeArchivedParam_returnsBadRequestProblemDetail() throws Exception {
        mockMvc.perform(get("/api/v1/workout-days")
                        .param("includeArchived", "notabool")
                        .header(USER_HEADER, "1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Invalid Parameter"))
                .andExpect(jsonPath("$.detail").value("Invalid value for parameter 'includeArchived'."));

        verifyNoInteractions(workoutDayService);
    }

    @Test
    void getWorkoutDays_missingUserHeader_returnsBadRequestProblemDetail() throws Exception {
        mockMvc.perform(get("/api/v1/workout-days"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Invalid Request"))
                .andExpect(jsonPath("$.detail").value("Header 'X-User-Id' is required and must be a positive integer."));

        verifyNoInteractions(workoutDayService);
    }

    @Test
    void getWorkoutDays_unknownUserHeader_returnsNotFoundProblemDetail() throws Exception {
        when(userService.existsById(99L)).thenReturn(false);

        mockMvc.perform(get("/api/v1/workout-days")
                        .header(USER_HEADER, "99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Resource Not Found"))
                .andExpect(jsonPath("$.detail").value("User not found for id: 99"));

        verifyNoInteractions(workoutDayService);
    }

    @Test
    void createWorkoutDay_returnsCreatedWithLocationAndBody() throws Exception {
        WorkoutDay created = new WorkoutDay(6L, "Arms & Abs", 6, true);
        when(workoutDayService.createWorkoutDay(USER_ID, "Arms & Abs", 6)).thenReturn(created);

        mockMvc.perform(post("/api/v1/workout-days")
                        .header(USER_HEADER, "1")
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
                .andExpect(jsonPath("$.rotationOrder").value(6))
                .andExpect(jsonPath("$.isActive").value(true));

        verify(workoutDayService).createWorkoutDay(USER_ID, "Arms & Abs", 6);
    }

    @Test
    void createWorkoutDay_returnsBadRequestForBlankNameAndNonPositiveRotationOrder() throws Exception {
        mockMvc.perform(post("/api/v1/workout-days")
                        .header(USER_HEADER, "1")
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
                        .header(USER_HEADER, "1")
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
        when(workoutDayService.createWorkoutDay(USER_ID, "Chest & Triceps", 1))
                .thenThrow(new DuplicateResourceException("Workout day already exists"));

        mockMvc.perform(post("/api/v1/workout-days")
                        .header(USER_HEADER, "1")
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

        verify(workoutDayService).createWorkoutDay(USER_ID, "Chest & Triceps", 1);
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

        when(workoutDayService.getLastSessionForWorkoutDay(USER_ID, 1L)).thenReturn(lastSession);

        mockMvc.perform(get("/api/v1/workout-days/1/last-session")
                        .header(USER_HEADER, "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.workoutDay.id").value(1))
                .andExpect(jsonPath("$.exercises[0].id").value(10))
                .andExpect(jsonPath("$.exercises[0].lastSessionId").value(99))
                .andExpect(jsonPath("$.exercises[0].sets[0].weightLbs").value(130.00));

        verify(workoutDayService).getLastSessionForWorkoutDay(USER_ID, 1L);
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

    @Test
    void updateWorkoutDay_returnsOkWithUpdatedFields() throws Exception {
        UpdateWorkoutDayRequest expectedRequest = new UpdateWorkoutDayRequest("Push Day", null, false);
        WorkoutDay updated = new WorkoutDay(1L, "Push Day", 1, false);
        when(workoutDayService.updateWorkoutDay(USER_ID, 1L, expectedRequest)).thenReturn(updated);

        mockMvc.perform(patch("/api/v1/workout-days/1")
                        .header(USER_HEADER, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Push Day",
                                  "isActive": false
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.name").value("Push Day"))
                .andExpect(jsonPath("$.rotationOrder").value(1))
                .andExpect(jsonPath("$.isActive").value(false));

        verify(workoutDayService).updateWorkoutDay(USER_ID, 1L, expectedRequest);
    }

    @Test
    void updateWorkoutDay_returnsBadRequestForEmptyPayload() throws Exception {
        UpdateWorkoutDayRequest emptyRequest = new UpdateWorkoutDayRequest(null, null, null);
        when(workoutDayService.updateWorkoutDay(USER_ID, 1L, emptyRequest))
                .thenThrow(new InvalidRequestException("At least one field must be provided to update a workout day."));

        mockMvc.perform(patch("/api/v1/workout-days/1")
                        .header(USER_HEADER, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Invalid Request"))
                .andExpect(jsonPath("$.detail").value("At least one field must be provided to update a workout day."));

        verify(workoutDayService).updateWorkoutDay(USER_ID, 1L, emptyRequest);
    }

    @Test
    void updateWorkoutDay_returnsBadRequestForBlankNameAndNonPositiveRotationOrder() throws Exception {
        mockMvc.perform(patch("/api/v1/workout-days/1")
                        .header(USER_HEADER, "1")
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
    void updateWorkoutDay_returnsNotFoundWhenWorkoutDayMissing() throws Exception {
        UpdateWorkoutDayRequest request = new UpdateWorkoutDayRequest("Push Day", null, null);
        when(workoutDayService.updateWorkoutDay(USER_ID, 99L, request))
                .thenThrow(new ResourceNotFoundException("Workout day not found for id: 99"));

        mockMvc.perform(patch("/api/v1/workout-days/99")
                        .header(USER_HEADER, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"Push Day\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Resource Not Found"))
                .andExpect(jsonPath("$.detail").value("Workout day not found for id: 99"));

        verify(workoutDayService).updateWorkoutDay(USER_ID, 99L, request);
    }

    @Test
    void updateWorkoutDay_returnsConflictOnDuplicateResource() throws Exception {
        UpdateWorkoutDayRequest request = new UpdateWorkoutDayRequest(null, 2, null);
        when(workoutDayService.updateWorkoutDay(USER_ID, 1L, request))
                .thenThrow(new DuplicateResourceException("Workout day 'Chest & Triceps' or rotation order 2 already exists."));

        mockMvc.perform(patch("/api/v1/workout-days/1")
                        .header(USER_HEADER, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rotationOrder\": 2}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Conflict"))
                .andExpect(jsonPath("$.detail").value("Workout day 'Chest & Triceps' or rotation order 2 already exists."));

        verify(workoutDayService).updateWorkoutDay(USER_ID, 1L, request);
    }

    @Test
    void updateWorkoutDay_returnsConflictWhenArchivingDayWithActiveSession() throws Exception {
        UpdateWorkoutDayRequest request = new UpdateWorkoutDayRequest(null, null, false);
        when(workoutDayService.updateWorkoutDay(USER_ID, 1L, request))
                .thenThrow(new InvalidSessionStateException("Cannot archive workout day while an active session is in progress for this day."));

        mockMvc.perform(patch("/api/v1/workout-days/1")
                        .header(USER_HEADER, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"isActive\": false}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Invalid Session State"))
                .andExpect(jsonPath("$.detail").value("Cannot archive workout day while an active session is in progress for this day."));

        verify(workoutDayService).updateWorkoutDay(USER_ID, 1L, request);
    }
}
