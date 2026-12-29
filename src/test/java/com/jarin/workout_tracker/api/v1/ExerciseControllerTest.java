package com.jarin.workout_tracker.api.v1;

import com.jarin.workout_tracker.domain.EquipmentType;
import com.jarin.workout_tracker.domain.Exercise;
import com.jarin.workout_tracker.domain.ExerciseCatalogItem;
import com.jarin.workout_tracker.domain.ExerciseHistory;
import com.jarin.workout_tracker.domain.ExerciseHistoryEntry;
import com.jarin.workout_tracker.exception.GlobalExceptionHandler;
import com.jarin.workout_tracker.exception.ResourceNotFoundException;
import com.jarin.workout_tracker.service.ExerciseService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ExerciseController.class)
@Import(GlobalExceptionHandler.class)
class ExerciseControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ExerciseService exerciseService;

    @Test
    void listActiveExercises_returnsOkWithOrderedCatalog() throws Exception {
        when(exerciseService.listActiveExercises()).thenReturn(List.of(
                new ExerciseCatalogItem(1L, 1L, "Chest & Triceps", "Chest Press Machine", "Chest", EquipmentType.MACHINE, "Seat 4", true),
                new ExerciseCatalogItem(7L, 2L, "Back & Biceps", "Lat Pulldown", "Back", EquipmentType.MACHINE, null, true)
        ));

        mockMvc.perform(get("/api/v1/exercises"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].workoutDayId").value(1))
                .andExpect(jsonPath("$[0].workoutDayName").value("Chest & Triceps"))
                .andExpect(jsonPath("$[0].name").value("Chest Press Machine"))
                .andExpect(jsonPath("$[0].muscleGroup").value("Chest"))
                .andExpect(jsonPath("$[0].equipmentType").value("MACHINE"))
                .andExpect(jsonPath("$[0].defaultNotes").value("Seat 4"))
                .andExpect(jsonPath("$[0].isActive").value(true))
                .andExpect(jsonPath("$[1].id").value(7))
                .andExpect(jsonPath("$[1].workoutDayName").value("Back & Biceps"))
                .andExpect(jsonPath("$[1].defaultNotes").isEmpty());

        verify(exerciseService).listActiveExercises();
    }

    @Test
    void listActiveExercises_returnsOkWithEmptyArrayWhenCatalogEmpty() throws Exception {
        when(exerciseService.listActiveExercises()).thenReturn(List.of());

        mockMvc.perform(get("/api/v1/exercises"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$.length()").value(0));

        verify(exerciseService).listActiveExercises();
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
                                new BigDecimal("1500.00")
                        )
                )
        );
        when(exerciseService.getExerciseHistory(1L)).thenReturn(history);

        mockMvc.perform(get("/api/v1/exercises/1/history"))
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
                .andExpect(jsonPath("$.history[1].sessionId").value(14))
                .andExpect(jsonPath("$.history[1].workoutDayName").value("Shoulders & Upper Body"))
                .andExpect(jsonPath("$.history[1].topWeightDeltaLbs").value(10.00))
                .andExpect(jsonPath("$.history[1].volumeDeltaLbs").value(1500.00));

        verify(exerciseService).getExerciseHistory(1L);
    }

    @Test
    void getExerciseHistory_returnsNotFoundForUnknownExercise() throws Exception {
        when(exerciseService.getExerciseHistory(999L))
                .thenThrow(new ResourceNotFoundException("Exercise not found for id: 999"));

        mockMvc.perform(get("/api/v1/exercises/999/history"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Resource Not Found"))
                .andExpect(jsonPath("$.detail").value("Exercise not found for id: 999"));

        verify(exerciseService).getExerciseHistory(999L);
    }

    @Test
    void getExerciseHistory_returnsBadRequestForNonNumericId() throws Exception {
        mockMvc.perform(get("/api/v1/exercises/abc/history"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Invalid Parameter"))
                .andExpect(jsonPath("$.detail").value("Invalid value for parameter 'id'."));

        verifyNoInteractions(exerciseService);
    }
}
