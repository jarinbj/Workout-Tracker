package com.jarin.workout_tracker.api.v1;

import com.jarin.workout_tracker.api.v1.dto.AbandonSessionRequest;
import com.jarin.workout_tracker.api.v1.dto.CompleteSessionRequest;
import com.jarin.workout_tracker.api.v1.dto.LogSetRequest;
import com.jarin.workout_tracker.api.v1.dto.StartSessionRequest;
import com.jarin.workout_tracker.config.UserContextInterceptor;
import com.jarin.workout_tracker.domain.EquipmentType;
import com.jarin.workout_tracker.domain.ExerciseSet;
import com.jarin.workout_tracker.domain.LoggedSetResult;
import com.jarin.workout_tracker.domain.SessionDetail;
import com.jarin.workout_tracker.domain.SessionSetDetail;
import com.jarin.workout_tracker.domain.SessionStatus;
import com.jarin.workout_tracker.domain.SessionSummary;
import com.jarin.workout_tracker.domain.WorkoutSession;
import com.jarin.workout_tracker.exception.GlobalExceptionHandler;
import com.jarin.workout_tracker.exception.InvalidRequestException;
import com.jarin.workout_tracker.exception.InvalidSessionStateException;
import com.jarin.workout_tracker.exception.ResourceNotFoundException;
import com.jarin.workout_tracker.service.UserService;
import com.jarin.workout_tracker.service.WorkoutSessionService;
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
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(WorkoutSessionController.class)
@Import(GlobalExceptionHandler.class)
class WorkoutSessionControllerTest {

    private static final Long USER_ID = 1L;
    private static final String USER_HEADER = UserContextInterceptor.USER_ID_HEADER;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private WorkoutSessionService workoutSessionService;

    @MockitoBean
    private UserService userService;

    private static final Instant STARTED_AT = Instant.parse("2026-12-27T18:00:00Z");
    private static final Instant COMPLETED_AT = Instant.parse("2026-12-27T18:05:00Z");

    @BeforeEach
    void setUpUser() {
        when(userService.existsById(USER_ID)).thenReturn(true);
    }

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
        when(workoutSessionService.getSessionDetail(USER_ID, 10L)).thenReturn(detail);

        mockMvc.perform(get("/api/v1/sessions/10")
                        .header(USER_HEADER, "1"))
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

        verify(workoutSessionService).getSessionDetail(USER_ID, 10L);
    }

    @Test
    void getSessionDetail_emptySets_returnsOkWithEmptyArray() throws Exception {
        SessionDetail detail = new SessionDetail(
                10L, 1L, "Chest & Triceps", SessionStatus.IN_PROGRESS, STARTED_AT, null, null, List.of()
        );
        when(workoutSessionService.getSessionDetail(USER_ID, 10L)).thenReturn(detail);

        mockMvc.perform(get("/api/v1/sessions/10")
                        .header(USER_HEADER, "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.sets").isArray())
                .andExpect(jsonPath("$.sets.length()").value(0));

        verify(workoutSessionService).getSessionDetail(USER_ID, 10L);
    }

    @Test
    void getSessionDetail_missingSession_returnsNotFoundProblemDetail() throws Exception {
        when(workoutSessionService.getSessionDetail(USER_ID, 999L))
                .thenThrow(new ResourceNotFoundException("Session not found for workout session id: 999"));

        mockMvc.perform(get("/api/v1/sessions/999")
                        .header(USER_HEADER, "1"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Resource Not Found"))
                .andExpect(jsonPath("$.detail").value("Session not found for workout session id: 999"));
    }

    @Test
    void getSessionDetail_nonNumericSessionId_returnsBadRequestProblemDetail() throws Exception {
        mockMvc.perform(get("/api/v1/sessions/abc")
                        .header(USER_HEADER, "1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Invalid Parameter"))
                .andExpect(jsonPath("$.detail").value("Invalid value for parameter 'sessionId'."));

        verifyNoInteractions(workoutSessionService);
    }

    @Test
    void deleteSet_inProgressSession_returnsNoContent() throws Exception {
        doNothing().when(workoutSessionService).deleteSet(USER_ID, 10L, 100L);

        mockMvc.perform(delete("/api/v1/sessions/10/sets/100")
                        .header(USER_HEADER, "1"))
                .andExpect(status().isNoContent());

        verify(workoutSessionService).deleteSet(USER_ID, 10L, 100L);
    }

    @Test
    void deleteSet_missingSessionOrSet_returnsNotFoundProblemDetail() throws Exception {
        doThrow(new ResourceNotFoundException("Set not found for id: 555 in session: 10"))
                .when(workoutSessionService).deleteSet(USER_ID, 10L, 555L);

        mockMvc.perform(delete("/api/v1/sessions/10/sets/555")
                        .header(USER_HEADER, "1"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Resource Not Found"))
                .andExpect(jsonPath("$.detail").value("Set not found for id: 555 in session: 10"));
    }

    @Test
    void deleteSet_finishedSession_returnsConflictProblemDetail() throws Exception {
        doThrow(new InvalidSessionStateException("Session is not in progress. Cannot delete set from session: 10"))
                .when(workoutSessionService).deleteSet(USER_ID, 10L, 100L);

        mockMvc.perform(delete("/api/v1/sessions/10/sets/100")
                        .header(USER_HEADER, "1"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Invalid Session State"))
                .andExpect(jsonPath("$.detail").value("Session is not in progress. Cannot delete set from session: 10"));
    }

    @Test
    void deleteSet_nonNumericSetId_returnsBadRequestProblemDetail() throws Exception {
        mockMvc.perform(delete("/api/v1/sessions/10/sets/abc")
                        .header(USER_HEADER, "1"))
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
        when(workoutSessionService.abandonSession(USER_ID, 10L, new AbandonSessionRequest("Started wrong day")))
                .thenReturn(abandoned);

        mockMvc.perform(patch("/api/v1/sessions/10/abandon")
                        .header(USER_HEADER, "1")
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

        verify(workoutSessionService).abandonSession(USER_ID, 10L, new AbandonSessionRequest("Started wrong day"));
    }

    @Test
    void abandonSession_withoutBody_returnsOkAndPassesNullRequest() throws Exception {
        WorkoutSession abandoned = new WorkoutSession(
                10L, 1L, SessionStatus.ABANDONED, STARTED_AT, COMPLETED_AT, "Existing note"
        );
        when(workoutSessionService.abandonSession(USER_ID, 10L, null)).thenReturn(abandoned);

        mockMvc.perform(patch("/api/v1/sessions/10/abandon")
                        .header(USER_HEADER, "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ABANDONED"))
                .andExpect(jsonPath("$.notes").value("Existing note"));

        verify(workoutSessionService).abandonSession(USER_ID, 10L, null);
    }

    @Test
    void abandonSession_missingSession_returnsNotFoundProblemDetail() throws Exception {
        when(workoutSessionService.abandonSession(USER_ID, 999L, null))
                .thenThrow(new ResourceNotFoundException("Session not found for workout session id: 999"));

        mockMvc.perform(patch("/api/v1/sessions/999/abandon")
                        .header(USER_HEADER, "1"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Resource Not Found"))
                .andExpect(jsonPath("$.detail").value("Session not found for workout session id: 999"));
    }

    @Test
    void abandonSession_alreadyFinished_returnsConflictProblemDetail() throws Exception {
        when(workoutSessionService.abandonSession(USER_ID, 10L, null))
                .thenThrow(new InvalidSessionStateException("Session is not in progress. Cannot abandon session: 10"));

        mockMvc.perform(patch("/api/v1/sessions/10/abandon")
                        .header(USER_HEADER, "1"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Invalid Session State"))
                .andExpect(jsonPath("$.detail").value("Session is not in progress. Cannot abandon session: 10"));
    }

    @Test
    void startSession_validRequest_returnsCreatedWithLocation() throws Exception {
        StartSessionRequest request = new StartSessionRequest(1L, "Morning lift");
        WorkoutSession created = new WorkoutSession(
                10L, 1L, SessionStatus.IN_PROGRESS, STARTED_AT, null, "Morning lift"
        );
        when(workoutSessionService.startSession(USER_ID, request)).thenReturn(created);

        mockMvc.perform(post("/api/v1/sessions")
                        .header(USER_HEADER, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "workoutDayId": 1,
                                  "notes": "Morning lift"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", containsString("/api/v1/sessions/10")))
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.workoutDayId").value(1))
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"));

        verify(workoutSessionService).startSession(USER_ID, request);
    }

    @Test
    void startSession_nonPositiveWorkoutDayId_returnsBadRequestProblemDetail() throws Exception {
        mockMvc.perform(post("/api/v1/sessions")
                        .header(USER_HEADER, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "workoutDayId": 0
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Validation Failed"))
                .andExpect(jsonPath("$.errors.workoutDayId").exists());

        verifyNoInteractions(workoutSessionService);
    }

    @Test
    void startSession_unsupportedMediaType_returns415ProblemDetail() throws Exception {
        mockMvc.perform(post("/api/v1/sessions")
                        .header(USER_HEADER, "1")
                        .contentType(MediaType.TEXT_PLAIN)
                        .content("workoutDayId=1"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.title").value("Unsupported Media Type"))
                .andExpect(jsonPath("$.status").value(415))
                .andExpect(jsonPath("$.detail").value(containsString("text/plain")));

        verifyNoInteractions(workoutSessionService);
    }

    @Test
    void logSet_validWeightedSet_returnsCreatedWithLocationAndPrFields() throws Exception {
        LogSetRequest request = new LogSetRequest(5L, null, new BigDecimal("200.25"), 7, null);
        ExerciseSet saved = new ExerciseSet(
                100L, 10L, 5L, 1, new BigDecimal("200.25"), 7, null, STARTED_AT
        );
        when(workoutSessionService.logSet(USER_ID, 10L, request))
                .thenReturn(new LoggedSetResult(saved, true, new BigDecimal("246.98")));

        mockMvc.perform(post("/api/v1/sessions/10/sets")
                        .header(USER_HEADER, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "exerciseId": 5,
                                  "weightLbs": 200.25,
                                  "reps": 7
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", containsString("/api/v1/sessions/10/sets/100")))
                .andExpect(jsonPath("$.id").value(100))
                .andExpect(jsonPath("$.weightLbs").value(200.25))
                .andExpect(jsonPath("$.reps").value(7))
                .andExpect(jsonPath("$.isPersonalRecord").value(true))
                .andExpect(jsonPath("$.estimated1Rm").value(246.98));

        verify(workoutSessionService).logSet(USER_ID, 10L, request);
    }

    @Test
    void logSet_weightExceedsNumeric62Max_returnsBadRequestProblemDetail() throws Exception {
        mockMvc.perform(post("/api/v1/sessions/10/sets")
                        .header(USER_HEADER, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "exerciseId": 5,
                                  "weightLbs": 10000,
                                  "reps": 10
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Validation Failed"))
                .andExpect(jsonPath("$.errors.weightLbs").exists());

        verifyNoInteractions(workoutSessionService);
    }

    @Test
    void logSet_weightExceedsTwoDecimalPlaces_returnsBadRequestProblemDetail() throws Exception {
        mockMvc.perform(post("/api/v1/sessions/10/sets")
                        .header(USER_HEADER, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "exerciseId": 5,
                                  "weightLbs": 100.125,
                                  "reps": 10
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Validation Failed"))
                .andExpect(jsonPath("$.errors.weightLbs").exists());

        verifyNoInteractions(workoutSessionService);
    }

    @Test
    void logSet_nonPositiveExerciseId_returnsBadRequestProblemDetail() throws Exception {
        mockMvc.perform(post("/api/v1/sessions/10/sets")
                        .header(USER_HEADER, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "exerciseId": 0,
                                  "weightLbs": 100,
                                  "reps": 10
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Validation Failed"))
                .andExpect(jsonPath("$.errors.exerciseId").exists());

        verifyNoInteractions(workoutSessionService);
    }

    @Test
    void logSet_allNullMetrics_returnsBadRequestProblemDetail() throws Exception {
        LogSetRequest emptyMetrics = new LogSetRequest(5L, null, null, null, null);
        when(workoutSessionService.logSet(USER_ID, 10L, emptyMetrics))
                .thenThrow(new InvalidRequestException("At least one of reps or durationSeconds must be provided."));

        mockMvc.perform(post("/api/v1/sessions/10/sets")
                        .header(USER_HEADER, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "exerciseId": 5
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Invalid Request"))
                .andExpect(jsonPath("$.detail").value("At least one of reps or durationSeconds must be provided."));

        verify(workoutSessionService).logSet(USER_ID, 10L, emptyMetrics);
    }

    @Test
    void logSet_weightedTimedSet_returnsCreatedWithNullE1rmAndFalsePr() throws Exception {
        LogSetRequest request = new LogSetRequest(30L, null, new BigDecimal("25.00"), null, 60);
        ExerciseSet saved = new ExerciseSet(
                106L, 10L, 30L, 1, new BigDecimal("25.00"), null, 60, STARTED_AT
        );
        when(workoutSessionService.logSet(USER_ID, 10L, request))
                .thenReturn(new LoggedSetResult(saved, false, null));

        mockMvc.perform(post("/api/v1/sessions/10/sets")
                        .header(USER_HEADER, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "exerciseId": 30,
                                  "weightLbs": 25.00,
                                  "durationSeconds": 60
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", containsString("/api/v1/sessions/10/sets/106")))
                .andExpect(jsonPath("$.id").value(106))
                .andExpect(jsonPath("$.weightLbs").value(25.00))
                .andExpect(jsonPath("$.reps").isEmpty())
                .andExpect(jsonPath("$.durationSeconds").value(60))
                .andExpect(jsonPath("$.isPersonalRecord").value(false))
                .andExpect(jsonPath("$.estimated1Rm").isEmpty());

        verify(workoutSessionService).logSet(USER_ID, 10L, request);
    }

    @Test
    void logSet_zeroDurationSeconds_returnsBadRequestProblemDetail() throws Exception {
        mockMvc.perform(post("/api/v1/sessions/10/sets")
                        .header(USER_HEADER, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "exerciseId": 30,
                                  "durationSeconds": 0
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Validation Failed"))
                .andExpect(jsonPath("$.errors.durationSeconds").exists());

        verifyNoInteractions(workoutSessionService);
    }

    @Test
    void logSet_exceedingUpperBounds_returnsBadRequestProblemDetailWithFieldErrors() throws Exception {
        mockMvc.perform(post("/api/v1/sessions/10/sets")
                        .header(USER_HEADER, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "exerciseId": 5,
                                  "setNumber": 1001,
                                  "weightLbs": 135,
                                  "reps": 10001,
                                  "durationSeconds": 86401
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Validation Failed"))
                .andExpect(jsonPath("$.errors.setNumber").exists())
                .andExpect(jsonPath("$.errors.reps").exists())
                .andExpect(jsonPath("$.errors.durationSeconds").exists());

        verifyNoInteractions(workoutSessionService);
    }

    @Test
    void logSet_atUpperBounds_returnsCreated() throws Exception {
        LogSetRequest request = new LogSetRequest(5L, 1000, new BigDecimal("9999.99"), 10000, 86400);
        ExerciseSet saved = new ExerciseSet(
                107L, 10L, 5L, 1000, new BigDecimal("9999.99"), 10000, 86400, STARTED_AT
        );
        when(workoutSessionService.logSet(USER_ID, 10L, request))
                .thenReturn(new LoggedSetResult(saved, false, new BigDecimal("3343329.99")));

        mockMvc.perform(post("/api/v1/sessions/10/sets")
                        .header(USER_HEADER, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "exerciseId": 5,
                                  "setNumber": 1000,
                                  "weightLbs": 9999.99,
                                  "reps": 10000,
                                  "durationSeconds": 86400
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.setNumber").value(1000))
                .andExpect(jsonPath("$.reps").value(10000))
                .andExpect(jsonPath("$.durationSeconds").value(86400));

        verify(workoutSessionService).logSet(USER_ID, 10L, request);
    }

    @Test
    void completeSession_withEmptyJsonObject_forwardsNullNotesAndPreservesExistingNotes() throws Exception {
        SessionSummary summary = new SessionSummary(
                10L, 1L, SessionStatus.COMPLETED, STARTED_AT, COMPLETED_AT, "Existing start note",
                300L, "00:05:00", 3, new BigDecimal("1500.00")
        );
        when(workoutSessionService.completeSession(USER_ID, 10L, new CompleteSessionRequest(null)))
                .thenReturn(summary);

        mockMvc.perform(patch("/api/v1/sessions/10/complete")
                        .header(USER_HEADER, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.notes").value("Existing start note"));

        verify(workoutSessionService).completeSession(USER_ID, 10L, new CompleteSessionRequest(null));
    }

    @Test
    void abandonSession_withEmptyJsonObject_forwardsNullNotesAndPreservesExistingNotes() throws Exception {
        WorkoutSession abandoned = new WorkoutSession(
                10L, 1L, SessionStatus.ABANDONED, STARTED_AT, COMPLETED_AT, "Existing start note"
        );
        when(workoutSessionService.abandonSession(USER_ID, 10L, new AbandonSessionRequest(null)))
                .thenReturn(abandoned);

        mockMvc.perform(patch("/api/v1/sessions/10/abandon")
                        .header(USER_HEADER, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ABANDONED"))
                .andExpect(jsonPath("$.notes").value("Existing start note"));

        verify(workoutSessionService).abandonSession(USER_ID, 10L, new AbandonSessionRequest(null));
    }

    @Test
    void getSessionDetail_unacceptableAcceptHeader_returns406ProblemDetail() throws Exception {
        SessionDetail detail = new SessionDetail(
                10L, 1L, "Chest & Triceps", SessionStatus.IN_PROGRESS, STARTED_AT, null, null, List.of()
        );
        when(workoutSessionService.getSessionDetail(USER_ID, 10L)).thenReturn(detail);

        mockMvc.perform(get("/api/v1/sessions/10")
                        .header(USER_HEADER, "1")
                        .accept(MediaType.TEXT_PLAIN))
                .andExpect(status().isNotAcceptable())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(406))
                .andExpect(jsonPath("$.title").value("Not Acceptable"))
                .andExpect(jsonPath("$.detail").value("Requested media type is not acceptable."));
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
