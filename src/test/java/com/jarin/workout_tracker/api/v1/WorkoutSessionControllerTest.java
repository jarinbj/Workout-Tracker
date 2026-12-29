package com.jarin.workout_tracker.api.v1;

import com.jarin.workout_tracker.api.v1.dto.AbandonSessionRequest;
import com.jarin.workout_tracker.domain.EquipmentType;
import com.jarin.workout_tracker.domain.SessionDetail;
import com.jarin.workout_tracker.domain.SessionSetDetail;
import com.jarin.workout_tracker.domain.SessionStatus;
import com.jarin.workout_tracker.domain.WorkoutSession;
import com.jarin.workout_tracker.exception.GlobalExceptionHandler;
import com.jarin.workout_tracker.exception.InvalidSessionStateException;
import com.jarin.workout_tracker.exception.ResourceNotFoundException;
import com.jarin.workout_tracker.service.WorkoutSessionService;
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
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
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

@WebMvcTest(WorkoutSessionController.class)
@Import(GlobalExceptionHandler.class)
class WorkoutSessionControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private WorkoutSessionService workoutSessionService;

    private static final Instant STARTED_AT = Instant.parse("2026-12-27T18:00:00Z");
    private static final Instant COMPLETED_AT = Instant.parse("2026-12-27T18:05:00Z");

    @Test
    void getSessionDetail_foundWithSets_returnsOkWithSessionAndSets() throws Exception {
        SessionDetail detail = new SessionDetail(
                10L,
                1L,
                "Chest & Triceps",
                SessionStatus.IN_PROGRESS,
                STARTED_AT,
                null,
                "Good warm-up",
                List.of(
                        new SessionSetDetail(
                                100L, 1L, "Chest Press Machine", "Chest", EquipmentType.MACHINE,
                                1, new BigDecimal("150.00"), 10, null, STARTED_AT.plusSeconds(120)
                        ),
                        new SessionSetDetail(
                                101L, 24L, "Stair Climber", "Cardio", EquipmentType.CARDIO,
                                1, null, null, 900, STARTED_AT.plusSeconds(300)
                        )
                )
        );
        when(workoutSessionService.getSessionDetail(10L)).thenReturn(detail);

        mockMvc.perform(get("/api/v1/sessions/10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.workoutDayId").value(1))
                .andExpect(jsonPath("$.workoutDayName").value("Chest & Triceps"))
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.notes").value("Good warm-up"))
                .andExpect(jsonPath("$.sets.length()").value(2))
                .andExpect(jsonPath("$.sets[0].id").value(100))
                .andExpect(jsonPath("$.sets[0].exerciseName").value("Chest Press Machine"))
                .andExpect(jsonPath("$.sets[0].muscleGroup").value("Chest"))
                .andExpect(jsonPath("$.sets[0].equipmentType").value("MACHINE"))
                .andExpect(jsonPath("$.sets[0].weightLbs").value(150.00))
                .andExpect(jsonPath("$.sets[0].reps").value(10))
                .andExpect(jsonPath("$.sets[1].exerciseName").value("Stair Climber"))
                .andExpect(jsonPath("$.sets[1].weightLbs").isEmpty())
                .andExpect(jsonPath("$.sets[1].durationSeconds").value(900));

        verify(workoutSessionService).getSessionDetail(10L);
    }

    @Test
    void getSessionDetail_emptySets_returnsOkWithEmptyArray() throws Exception {
        SessionDetail detail = new SessionDetail(
                10L, 1L, "Chest & Triceps", SessionStatus.IN_PROGRESS, STARTED_AT, null, null, List.of()
        );
        when(workoutSessionService.getSessionDetail(10L)).thenReturn(detail);

        mockMvc.perform(get("/api/v1/sessions/10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.sets").isArray())
                .andExpect(jsonPath("$.sets.length()").value(0));

        verify(workoutSessionService).getSessionDetail(10L);
    }

    @Test
    void getSessionDetail_missingSession_returnsNotFoundProblemDetail() throws Exception {
        when(workoutSessionService.getSessionDetail(999L))
                .thenThrow(new ResourceNotFoundException("Session not found for workout session id: 999"));

        mockMvc.perform(get("/api/v1/sessions/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Resource Not Found"))
                .andExpect(jsonPath("$.detail").value("Session not found for workout session id: 999"));
    }

    @Test
    void getSessionDetail_nonNumericSessionId_returnsBadRequestProblemDetail() throws Exception {
        mockMvc.perform(get("/api/v1/sessions/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Invalid Parameter"))
                .andExpect(jsonPath("$.detail").value("Invalid value for parameter 'sessionId'."));

        verifyNoInteractions(workoutSessionService);
    }

    @Test
    void deleteSet_inProgressSession_returnsNoContent() throws Exception {
        doNothing().when(workoutSessionService).deleteSet(10L, 100L);

        mockMvc.perform(delete("/api/v1/sessions/10/sets/100"))
                .andExpect(status().isNoContent());

        verify(workoutSessionService).deleteSet(10L, 100L);
    }

    @Test
    void deleteSet_missingSessionOrSet_returnsNotFoundProblemDetail() throws Exception {
        doThrow(new ResourceNotFoundException("Set not found for id: 555 in session: 10"))
                .when(workoutSessionService).deleteSet(10L, 555L);

        mockMvc.perform(delete("/api/v1/sessions/10/sets/555"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Resource Not Found"))
                .andExpect(jsonPath("$.detail").value("Set not found for id: 555 in session: 10"));
    }

    @Test
    void deleteSet_finishedSession_returnsConflictProblemDetail() throws Exception {
        doThrow(new InvalidSessionStateException("Session is not in progress. Cannot delete set from session: 10"))
                .when(workoutSessionService).deleteSet(10L, 100L);

        mockMvc.perform(delete("/api/v1/sessions/10/sets/100"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Invalid Session State"))
                .andExpect(jsonPath("$.detail").value("Session is not in progress. Cannot delete set from session: 10"));
    }

    @Test
    void deleteSet_nonNumericSetId_returnsBadRequestProblemDetail() throws Exception {
        mockMvc.perform(delete("/api/v1/sessions/10/sets/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Invalid Parameter"))
                .andExpect(jsonPath("$.detail").value("Invalid value for parameter 'setId'."));

        verifyNoInteractions(workoutSessionService);
    }

    @Test
    void abandonSession_withBody_returnsOkWithAbandonedSession() throws Exception {
        WorkoutSession abandoned = new WorkoutSession(
                10L, 1L, SessionStatus.ABANDONED, STARTED_AT, COMPLETED_AT, "Started wrong day"
        );
        when(workoutSessionService.abandonSession(10L, new AbandonSessionRequest("Started wrong day")))
                .thenReturn(abandoned);

        mockMvc.perform(patch("/api/v1/sessions/10/abandon")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "notes": "Started wrong day"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.workoutDayId").value(1))
                .andExpect(jsonPath("$.status").value("ABANDONED"))
                .andExpect(jsonPath("$.completedAt").value("2026-12-27T18:05:00Z"))
                .andExpect(jsonPath("$.notes").value("Started wrong day"));

        verify(workoutSessionService).abandonSession(10L, new AbandonSessionRequest("Started wrong day"));
    }

    @Test
    void abandonSession_withoutBody_returnsOkAndPassesNullRequest() throws Exception {
        WorkoutSession abandoned = new WorkoutSession(
                10L, 1L, SessionStatus.ABANDONED, STARTED_AT, COMPLETED_AT, "Existing note"
        );
        when(workoutSessionService.abandonSession(10L, null)).thenReturn(abandoned);

        mockMvc.perform(patch("/api/v1/sessions/10/abandon"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ABANDONED"))
                .andExpect(jsonPath("$.notes").value("Existing note"));

        verify(workoutSessionService).abandonSession(10L, null);
    }

    @Test
    void abandonSession_missingSession_returnsNotFoundProblemDetail() throws Exception {
        when(workoutSessionService.abandonSession(999L, null))
                .thenThrow(new ResourceNotFoundException("Session not found for workout session id: 999"));

        mockMvc.perform(patch("/api/v1/sessions/999/abandon"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Resource Not Found"))
                .andExpect(jsonPath("$.detail").value("Session not found for workout session id: 999"));
    }

    @Test
    void abandonSession_alreadyFinished_returnsConflictProblemDetail() throws Exception {
        when(workoutSessionService.abandonSession(10L, null))
                .thenThrow(new InvalidSessionStateException("Session is not in progress. Cannot abandon session: 10"));

        mockMvc.perform(patch("/api/v1/sessions/10/abandon"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Invalid Session State"))
                .andExpect(jsonPath("$.detail").value("Session is not in progress. Cannot abandon session: 10"));
    }

    @Test
    void wrongMethodOnCompleteEndpoint_returnsMethodNotAllowedProblemDetail() throws Exception {
        mockMvc.perform(post("/api/v1/sessions/10/complete"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(header().string("Allow", containsString("PATCH")))
                .andExpect(jsonPath("$.title").value("Method Not Allowed"))
                .andExpect(jsonPath("$.status").value(405));

        verifyNoInteractions(workoutSessionService);
    }
}
