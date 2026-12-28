package com.jarin.workout_tracker.api.v1;

import com.jarin.workout_tracker.api.v1.dto.AbandonSessionRequest;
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

import java.time.Instant;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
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
