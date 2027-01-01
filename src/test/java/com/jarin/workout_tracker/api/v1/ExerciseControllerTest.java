package com.jarin.workout_tracker.api.v1;

import com.jarin.workout_tracker.api.v1.dto.UpdateExerciseRequest;
import com.jarin.workout_tracker.config.UserContextInterceptor;
import com.jarin.workout_tracker.domain.EquipmentType;
import com.jarin.workout_tracker.domain.Exercise;
import com.jarin.workout_tracker.domain.ExerciseCatalogItem;
import com.jarin.workout_tracker.domain.ExerciseHistory;
import com.jarin.workout_tracker.domain.ExerciseHistoryEntry;
import com.jarin.workout_tracker.exception.DuplicateResourceException;
import com.jarin.workout_tracker.exception.GlobalExceptionHandler;
import com.jarin.workout_tracker.exception.InvalidRequestException;
import com.jarin.workout_tracker.exception.ResourceConflictException;
import com.jarin.workout_tracker.exception.ResourceNotFoundException;
import com.jarin.workout_tracker.service.ExerciseService;
import com.jarin.workout_tracker.service.UserService;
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

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ExerciseController.class)
@Import(GlobalExceptionHandler.class)
class ExerciseControllerTest {

    private static final Long USER_ID = 1L;
    private static final String USER_HEADER = UserContextInterceptor.USER_ID_HEADER;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ExerciseService exerciseService;

    @MockitoBean
    private UserService userService;

    @BeforeEach
    void setUpUser() {
        when(userService.existsById(USER_ID)).thenReturn(true);
    }

    @Test
    void listExercises_defaultReturnsOkWithOrderedActiveCatalog() throws Exception {
        when(exerciseService.listExercises(USER_ID, false)).thenReturn(List.of(
                new ExerciseCatalogItem(1L, 1L, "Chest & Triceps", true, "Chest Press Machine", "Chest", EquipmentType.MACHINE, "Seat 4", true),
                new ExerciseCatalogItem(7L, 2L, "Back & Biceps", true, "Lat Pulldown", "Back", EquipmentType.MACHINE, null, true)
        ));

        mockMvc.perform(get("/api/v1/exercises")
                        .header(USER_HEADER, "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].workoutDayId").value(1))
                .andExpect(jsonPath("$[0].workoutDayName").value("Chest & Triceps"))
                .andExpect(jsonPath("$[0].workoutDayIsActive").value(true))
                .andExpect(jsonPath("$[0].name").value("Chest Press Machine"))
                .andExpect(jsonPath("$[0].muscleGroup").value("Chest"))
                .andExpect(jsonPath("$[0].equipmentType").value("MACHINE"))
                .andExpect(jsonPath("$[0].defaultNotes").value("Seat 4"))
                .andExpect(jsonPath("$[0].isActive").value(true))
                .andExpect(jsonPath("$[1].id").value(7))
                .andExpect(jsonPath("$[1].workoutDayName").value("Back & Biceps"))
                .andExpect(jsonPath("$[1].workoutDayIsActive").value(true))
                .andExpect(jsonPath("$[1].defaultNotes").isEmpty());

        verify(exerciseService).listExercises(USER_ID, false);
    }

    @Test
    void listExercises_includeArchivedTrue_returnsArchivedExercisesAndParentDayStatus() throws Exception {
        when(exerciseService.listExercises(USER_ID, true)).thenReturn(List.of(
                new ExerciseCatalogItem(1L, 1L, "Chest & Triceps", true, "Chest Press Machine", "Chest", EquipmentType.MACHINE, "Seat 4", true),
                new ExerciseCatalogItem(2L, 1L, "Chest & Triceps", true, "Pec Deck", "Chest", EquipmentType.MACHINE, null, false),
                new ExerciseCatalogItem(24L, 5L, "Cardio & Core", false, "Stair Climber", "Cardio", EquipmentType.CARDIO, null, false)
        ));

        mockMvc.perform(get("/api/v1/exercises")
                        .param("includeArchived", "true")
                        .header(USER_HEADER, "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].isActive").value(true))
                .andExpect(jsonPath("$[0].workoutDayIsActive").value(true))
                .andExpect(jsonPath("$[1].id").value(2))
                .andExpect(jsonPath("$[1].isActive").value(false))
                .andExpect(jsonPath("$[1].workoutDayIsActive").value(true))
                .andExpect(jsonPath("$[2].id").value(24))
                .andExpect(jsonPath("$[2].workoutDayName").value("Cardio & Core"))
                .andExpect(jsonPath("$[2].isActive").value(false))
                .andExpect(jsonPath("$[2].workoutDayIsActive").value(false));

        verify(exerciseService).listExercises(USER_ID, true);
    }

    @Test
    void listExercises_invalidIncludeArchivedParam_returnsBadRequestProblemDetail() throws Exception {
        mockMvc.perform(get("/api/v1/exercises")
                        .param("includeArchived", "notabool")
                        .header(USER_HEADER, "1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Invalid Parameter"))
                .andExpect(jsonPath("$.detail").value("Invalid value for parameter 'includeArchived'."));

        verifyNoInteractions(exerciseService);
    }

    @Test
    void listExercises_returnsOkWithEmptyArrayWhenCatalogEmpty() throws Exception {
        when(exerciseService.listExercises(USER_ID, false)).thenReturn(List.of());

        mockMvc.perform(get("/api/v1/exercises")
                        .header(USER_HEADER, "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$.length()").value(0));

        verify(exerciseService).listExercises(USER_ID, false);
    }

    @Test
    void getExerciseHistory_returnsOkWithExerciseMetadataAndHistory() throws Exception {
        Exercise exercise = new Exercise(1L, 1L, "Chest Press Machine", "Chest", EquipmentType.MACHINE, "Seat 4", true);
        ExerciseHistory history = new ExerciseHistory(
                exercise,
                List.of(
                        new ExerciseHistoryEntry(
                                10L,
                                Instant.parse("2026-12-10T18:00:00Z"),
                                "Chest & Triceps",
                                3,
                                new BigDecimal("150.00"),
                                new BigDecimal("4500.00"),
                                null,
                                null,
                                null,
                                null,
                                null
                        ),
                        new ExerciseHistoryEntry(
                                14L,
                                Instant.parse("2026-12-17T18:00:00Z"),
                                "Shoulders & Upper Body",
                                4,
                                new BigDecimal("160.00"),
                                new BigDecimal("6000.00"),
                                new BigDecimal("10.00"),
                                new BigDecimal("1500.00"),
                                null,
                                null,
                                null
                        )
                )
        );
        when(exerciseService.getExerciseHistory(USER_ID, 1L)).thenReturn(history);

        mockMvc.perform(get("/api/v1/exercises/1/history")
                        .header(USER_HEADER, "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.exerciseId").value(1))
                .andExpect(jsonPath("$.name").value("Chest Press Machine"))
                .andExpect(jsonPath("$.muscleGroup").value("Chest"))
                .andExpect(jsonPath("$.equipmentType").value("MACHINE"))
                .andExpect(jsonPath("$.defaultNotes").value("Seat 4"))
                .andExpect(jsonPath("$.history.length()").value(2))
                .andExpect(jsonPath("$.history[0].sessionId").value(10))
                .andExpect(jsonPath("$.history[0].topWeightDeltaLbs").isEmpty())
                .andExpect(jsonPath("$.history[0].volumeDeltaLbs").isEmpty())
                .andExpect(jsonPath("$.history[0].topDurationSeconds").isEmpty())
                .andExpect(jsonPath("$.history[0].totalDurationSeconds").isEmpty())
                .andExpect(jsonPath("$.history[0].topDurationDeltaSeconds").isEmpty())
                .andExpect(jsonPath("$.history[1].sessionId").value(14))
                .andExpect(jsonPath("$.history[1].workoutDayName").value("Shoulders & Upper Body"))
                .andExpect(jsonPath("$.history[1].topWeightDeltaLbs").value(10.00))
                .andExpect(jsonPath("$.history[1].volumeDeltaLbs").value(1500.00))
                .andExpect(jsonPath("$.history[1].topDurationSeconds").isEmpty())
                .andExpect(jsonPath("$.history[1].totalDurationSeconds").isEmpty())
                .andExpect(jsonPath("$.history[1].topDurationDeltaSeconds").isEmpty());

        verify(exerciseService).getExerciseHistory(USER_ID, 1L);
    }

    @Test
    void getExerciseHistory_timedAndWeightedTimedEntries_serializesDurationFieldsAndDeltas() throws Exception {
        Exercise plank = new Exercise(30L, 5L, "Plank", "Core", EquipmentType.BODYWEIGHT, null, true);
        ExerciseHistory history = new ExerciseHistory(
                plank,
                List.of(
                        new ExerciseHistoryEntry(
                                20L,
                                Instant.parse("2026-12-10T18:00:00Z"),
                                "Cardio & Core",
                                2,
                                null,
                                BigDecimal.ZERO,
                                null,
                                null,
                                60,
                                115L,
                                null
                        ),
                        new ExerciseHistoryEntry(
                                25L,
                                Instant.parse("2026-12-14T18:00:00Z"),
                                "Chest & Triceps",
                                2,
                                new BigDecimal("25.00"),
                                BigDecimal.ZERO,
                                null,
                                null,
                                75,
                                135L,
                                15
                        )
                )
        );
        when(exerciseService.getExerciseHistory(USER_ID, 30L)).thenReturn(history);

        mockMvc.perform(get("/api/v1/exercises/30/history")
                        .header(USER_HEADER, "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.exerciseId").value(30))
                .andExpect(jsonPath("$.equipmentType").value("BODYWEIGHT"))
                .andExpect(jsonPath("$.history.length()").value(2))
                .andExpect(jsonPath("$.history[0].sessionId").value(20))
                .andExpect(jsonPath("$.history[0].topWeightLbs").isEmpty())
                .andExpect(jsonPath("$.history[0].topDurationSeconds").value(60))
                .andExpect(jsonPath("$.history[0].totalDurationSeconds").value(115))
                .andExpect(jsonPath("$.history[0].topDurationDeltaSeconds").isEmpty())
                .andExpect(jsonPath("$.history[1].sessionId").value(25))
                .andExpect(jsonPath("$.history[1].workoutDayName").value("Chest & Triceps"))
                .andExpect(jsonPath("$.history[1].topWeightLbs").value(25.00))
                .andExpect(jsonPath("$.history[1].totalVolumeLbs").value(0))
                .andExpect(jsonPath("$.history[1].volumeDeltaLbs").isEmpty())
                .andExpect(jsonPath("$.history[1].topDurationSeconds").value(75))
                .andExpect(jsonPath("$.history[1].totalDurationSeconds").value(135))
                .andExpect(jsonPath("$.history[1].topDurationDeltaSeconds").value(15));

        verify(exerciseService).getExerciseHistory(USER_ID, 30L);
    }

    @Test
    void getExerciseHistory_returnsNotFoundForUnknownExercise() throws Exception {
        when(exerciseService.getExerciseHistory(USER_ID, 999L))
                .thenThrow(new ResourceNotFoundException("Exercise not found for id: 999"));

        mockMvc.perform(get("/api/v1/exercises/999/history")
                        .header(USER_HEADER, "1"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Resource Not Found"))
                .andExpect(jsonPath("$.detail").value("Exercise not found for id: 999"));

        verify(exerciseService).getExerciseHistory(USER_ID, 999L);
    }

    @Test
    void getExerciseHistory_returnsBadRequestForNonNumericId() throws Exception {
        mockMvc.perform(get("/api/v1/exercises/abc/history")
                        .header(USER_HEADER, "1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Invalid Parameter"))
                .andExpect(jsonPath("$.detail").value("Invalid value for parameter 'id'."));

        verifyNoInteractions(exerciseService);
    }

    @Test
    void updateExercise_returnsOkWithUpdatedExercise() throws Exception {
        UpdateExerciseRequest expectedRequest = new UpdateExerciseRequest(null, null, null, null, "", false);
        Exercise updated = new Exercise(1L, 1L, "Chest Press Machine", "Chest", EquipmentType.MACHINE, null, false);
        when(exerciseService.updateExercise(USER_ID, 1L, expectedRequest)).thenReturn(updated);

        mockMvc.perform(patch("/api/v1/exercises/1")
                        .header(USER_HEADER, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "defaultNotes": "",
                                  "isActive": false
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.workoutDayId").value(1))
                .andExpect(jsonPath("$.name").value("Chest Press Machine"))
                .andExpect(jsonPath("$.defaultNotes").isEmpty())
                .andExpect(jsonPath("$.isActive").value(false));

        verify(exerciseService).updateExercise(USER_ID, 1L, expectedRequest);
    }

    @Test
    void updateExercise_returnsBadRequestForEmptyPayload() throws Exception {
        UpdateExerciseRequest emptyRequest = new UpdateExerciseRequest(null, null, null, null, null, null);
        when(exerciseService.updateExercise(USER_ID, 1L, emptyRequest))
                .thenThrow(new InvalidRequestException("At least one field must be provided to update an exercise."));

        mockMvc.perform(patch("/api/v1/exercises/1")
                        .header(USER_HEADER, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Invalid Request"))
                .andExpect(jsonPath("$.detail").value("At least one field must be provided to update an exercise."));

        verify(exerciseService).updateExercise(USER_ID, 1L, emptyRequest);
    }

    @Test
    void updateExercise_returnsBadRequestForBlankFieldsAndNonPositiveWorkoutDayId() throws Exception {
        mockMvc.perform(patch("/api/v1/exercises/1")
                        .header(USER_HEADER, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "workoutDayId": 0,
                                  "name": "   ",
                                  "muscleGroup": ""
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Validation Failed"))
                .andExpect(jsonPath("$.errors.workoutDayId").exists())
                .andExpect(jsonPath("$.errors.name").exists())
                .andExpect(jsonPath("$.errors.muscleGroup").exists());

        verifyNoInteractions(exerciseService);
    }

    @Test
    void updateExercise_returnsBadRequestForInvalidEquipmentType() throws Exception {
        mockMvc.perform(patch("/api/v1/exercises/1")
                        .header(USER_HEADER, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "equipmentType": "CABLE_INVALID"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Malformed Request"));

        verifyNoInteractions(exerciseService);
    }

    @Test
    void updateExercise_returnsNotFoundWhenExerciseOrTargetDayMissing() throws Exception {
        UpdateExerciseRequest request = new UpdateExerciseRequest(99L, null, null, null, null, null);
        when(exerciseService.updateExercise(USER_ID, 1L, request))
                .thenThrow(new ResourceNotFoundException("Workout day not found for id: 99"));

        mockMvc.perform(patch("/api/v1/exercises/1")
                        .header(USER_HEADER, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"workoutDayId\": 99}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Resource Not Found"))
                .andExpect(jsonPath("$.detail").value("Workout day not found for id: 99"));

        verify(exerciseService).updateExercise(USER_ID, 1L, request);
    }

    @Test
    void updateExercise_returnsConflictOnDuplicateExercise() throws Exception {
        UpdateExerciseRequest request = new UpdateExerciseRequest(null, "Incline Press", null, null, null, null);
        when(exerciseService.updateExercise(USER_ID, 1L, request))
                .thenThrow(new DuplicateResourceException("Exercise 'Incline Press' already exists for workout day id: 1"));

        mockMvc.perform(patch("/api/v1/exercises/1")
                        .header(USER_HEADER, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"Incline Press\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Conflict"))
                .andExpect(jsonPath("$.detail").value("Exercise 'Incline Press' already exists for workout day id: 1"));

        verify(exerciseService).updateExercise(USER_ID, 1L, request);
    }

    @Test
    void updateExercise_returnsConflictOnReactivatingUnderArchivedDay() throws Exception {
        UpdateExerciseRequest request = new UpdateExerciseRequest(null, null, null, null, null, true);
        when(exerciseService.updateExercise(USER_ID, 1L, request))
                .thenThrow(new ResourceConflictException("Cannot reactivate exercise while its workout day (5) is archived."));

        mockMvc.perform(patch("/api/v1/exercises/1")
                        .header(USER_HEADER, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"isActive\": true}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Conflict"))
                .andExpect(jsonPath("$.detail").value("Cannot reactivate exercise while its workout day (5) is archived."));

        verify(exerciseService).updateExercise(USER_ID, 1L, request);
    }
}
