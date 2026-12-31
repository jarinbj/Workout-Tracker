package com.jarin.workout_tracker.api.v1;

import com.jarin.workout_tracker.config.UserContextInterceptor;
import com.jarin.workout_tracker.domain.NextRotation;
import com.jarin.workout_tracker.domain.WorkoutDay;
import com.jarin.workout_tracker.domain.WorkoutDayLastSession;
import com.jarin.workout_tracker.exception.GlobalExceptionHandler;
import com.jarin.workout_tracker.service.RotationService;
import com.jarin.workout_tracker.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(RotationController.class)
@Import(GlobalExceptionHandler.class)
class RotationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private RotationService rotationService;

    @MockitoBean
    private UserService userService;

    @Test
    void getNextRotation_withValidTrimmedUserHeader_forwardsUserId() throws Exception {
        WorkoutDay day = new WorkoutDay(1L, "Chest & Triceps", 1, true);
        NextRotation nextRotation = new NextRotation(null, new WorkoutDayLastSession(day, List.of()));
        when(userService.existsById(2L)).thenReturn(true);
        when(rotationService.getNextRotation(2L)).thenReturn(nextRotation);

        mockMvc.perform(get("/api/v1/rotation/next")
                        .header(UserContextInterceptor.USER_ID_HEADER, " 2 "))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.workoutDay.id").value(1))
                .andExpect(jsonPath("$.workoutDay.name").value("Chest & Triceps"));

        verify(userService).existsById(2L);
        verify(rotationService).getNextRotation(2L);
    }

    @Test
    void getNextRotation_missingOrBlankUserHeader_returnsBadRequestProblemDetail() throws Exception {
        mockMvc.perform(get("/api/v1/rotation/next"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Invalid Request"))
                .andExpect(jsonPath("$.detail").value("Header 'X-User-Id' is required and must be a positive integer."));

        mockMvc.perform(get("/api/v1/rotation/next")
                        .header(UserContextInterceptor.USER_ID_HEADER, "   "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Invalid Request"));

        verifyNoInteractions(userService, rotationService);
    }

    @Test
    void getNextRotation_malformedOrNonPositiveUserHeader_returnsBadRequestProblemDetail() throws Exception {
        for (String invalidHeader : List.of("abc", "0", "-5", "+1", "1.5", "999999999999999999999")) {
            mockMvc.perform(get("/api/v1/rotation/next")
                            .header(UserContextInterceptor.USER_ID_HEADER, invalidHeader))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.title").value("Invalid Request"))
                    .andExpect(jsonPath("$.detail").value("Header 'X-User-Id' must be a positive integer."));
        }

        verifyNoInteractions(userService, rotationService);
    }

    @Test
    void getNextRotation_unknownUserHeader_returnsNotFoundProblemDetail() throws Exception {
        when(userService.existsById(999L)).thenReturn(false);

        mockMvc.perform(get("/api/v1/rotation/next")
                        .header(UserContextInterceptor.USER_ID_HEADER, "999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Resource Not Found"))
                .andExpect(jsonPath("$.detail").value("User not found for id: 999"));

        verify(userService).existsById(999L);
        verifyNoInteractions(rotationService);
    }
}
