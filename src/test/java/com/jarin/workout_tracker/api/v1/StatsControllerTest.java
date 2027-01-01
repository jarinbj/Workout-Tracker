package com.jarin.workout_tracker.api.v1;

import com.jarin.workout_tracker.config.UserContextInterceptor;
import com.jarin.workout_tracker.domain.MuscleGroupVolume;
import com.jarin.workout_tracker.domain.WeeklyVolume;
import com.jarin.workout_tracker.exception.GlobalExceptionHandler;
import com.jarin.workout_tracker.exception.InvalidRequestException;
import com.jarin.workout_tracker.service.StatsService;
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
import java.time.LocalDate;
import java.util.List;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(StatsController.class)
@Import(GlobalExceptionHandler.class)
class StatsControllerTest {

    private static final Long USER_ID = 1L;
    private static final String USER_HEADER = UserContextInterceptor.USER_ID_HEADER;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private StatsService statsService;

    @MockitoBean
    private UserService userService;

    @BeforeEach
    void setUpUser() {
        when(userService.existsById(USER_ID)).thenReturn(true);
    }

    @Test
    void getWeeklyVolume_returnsOkWithWeeklyVolumePayload() throws Exception {
        LocalDate weekStart = LocalDate.of(2026, 12, 14);
        WeeklyVolume weeklyVolume = new WeeklyVolume(
                weekStart,
                Instant.parse("2026-12-14T00:00:00Z"),
                Instant.parse("2026-12-21T00:00:00Z"),
                "UTC",
                1,
                List.of(
                        new MuscleGroupVolume("Chest", 4, new BigDecimal("6000.00")),
                        new MuscleGroupVolume("Core", 1, BigDecimal.ZERO)
                )
        );
        when(statsService.getWeeklyVolume(USER_ID, weekStart, 1, null)).thenReturn(weeklyVolume);

        mockMvc.perform(get("/api/v1/stats/weekly-volume")
                        .header(USER_HEADER, "1")
                        .param("weekStart", "2026-12-14")
                        .param("minSets", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.weekStart").value("2026-12-14"))
                .andExpect(jsonPath("$.windowStart").value("2026-12-14T00:00:00Z"))
                .andExpect(jsonPath("$.windowEnd").value("2026-12-21T00:00:00Z"))
                .andExpect(jsonPath("$.timeZone").value("UTC"))
                .andExpect(jsonPath("$.minSets").value(1))
                .andExpect(jsonPath("$.muscleGroups.length()").value(2))
                .andExpect(jsonPath("$.muscleGroups[0].muscleGroup").value("Chest"))
                .andExpect(jsonPath("$.muscleGroups[0].totalSets").value(4))
                .andExpect(jsonPath("$.muscleGroups[0].totalVolumeLbs").value(6000.00))
                .andExpect(jsonPath("$.muscleGroups[1].muscleGroup").value("Core"))
                .andExpect(jsonPath("$.muscleGroups[1].totalSets").value(1))
                .andExpect(jsonPath("$.muscleGroups[1].totalVolumeLbs").value(0));

        verify(statsService).getWeeklyVolume(USER_ID, weekStart, 1, null);
    }

    @Test
    void getWeeklyVolume_forwardsTimeZoneParameterAndReturnsResolvedTimeZone() throws Exception {
        LocalDate weekStart = LocalDate.of(2026, 12, 21);
        WeeklyVolume weeklyVolume = new WeeklyVolume(
                weekStart,
                Instant.parse("2026-12-21T07:00:00Z"),
                Instant.parse("2026-12-28T07:00:00Z"),
                "America/Denver",
                0,
                List.of(new MuscleGroupVolume("Back", 6, new BigDecimal("9000.00")))
        );
        when(statsService.getWeeklyVolume(USER_ID, weekStart, 0, "America/Denver")).thenReturn(weeklyVolume);

        mockMvc.perform(get("/api/v1/stats/weekly-volume")
                        .header(USER_HEADER, "1")
                        .param("weekStart", "2026-12-21")
                        .param("timeZone", "America/Denver"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.weekStart").value("2026-12-21"))
                .andExpect(jsonPath("$.windowStart").value("2026-12-21T07:00:00Z"))
                .andExpect(jsonPath("$.windowEnd").value("2026-12-28T07:00:00Z"))
                .andExpect(jsonPath("$.timeZone").value("America/Denver"))
                .andExpect(jsonPath("$.minSets").value(0))
                .andExpect(jsonPath("$.muscleGroups[0].muscleGroup").value("Back"));

        verify(statsService).getWeeklyVolume(USER_ID, weekStart, 0, "America/Denver");
    }

    @Test
    void getWeeklyVolume_returnsBadRequestForMalformedWeekStart() throws Exception {
        mockMvc.perform(get("/api/v1/stats/weekly-volume")
                        .header(USER_HEADER, "1")
                        .param("weekStart", "not-a-date"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Invalid Parameter"))
                .andExpect(jsonPath("$.detail").value("Invalid value for parameter 'weekStart'."));

        verifyNoInteractions(statsService);
    }

    @Test
    void getWeeklyVolume_returnsBadRequestForNegativeMinSets() throws Exception {
        mockMvc.perform(get("/api/v1/stats/weekly-volume")
                        .header(USER_HEADER, "1")
                        .param("minSets", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Validation Failed"))
                .andExpect(jsonPath("$.errors.minSets").value("minSets must be greater than or equal to 0"));

        verifyNoInteractions(statsService);
    }

    @Test
    void getWeeklyVolume_returnsBadRequestWhenServiceThrowsInvalidRequestException() throws Exception {
        when(statsService.getWeeklyVolume(USER_ID, null, 0, "Mars/Olympus_Mons"))
                .thenThrow(new InvalidRequestException("Invalid timeZone: 'Mars/Olympus_Mons'"));

        mockMvc.perform(get("/api/v1/stats/weekly-volume")
                        .header(USER_HEADER, "1")
                        .param("timeZone", "Mars/Olympus_Mons"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Invalid Request"))
                .andExpect(jsonPath("$.detail").value("Invalid timeZone: 'Mars/Olympus_Mons'"));

        verify(statsService).getWeeklyVolume(USER_ID, null, 0, "Mars/Olympus_Mons");
    }

    @Test
    void getWeeklyVolume_returnsBadRequestForOutOfRangeWeekStartYear() throws Exception {
        LocalDate extremeDate = LocalDate.of(300000, 1, 1);
        when(statsService.getWeeklyVolume(USER_ID, extremeDate, 0, null))
                .thenThrow(new InvalidRequestException("weekStart year must be between 1900 and 9999"));

        mockMvc.perform(get("/api/v1/stats/weekly-volume")
                        .header(USER_HEADER, "1")
                        .param("weekStart", "+300000-01-01"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Invalid Request"))
                .andExpect(jsonPath("$.detail").value("weekStart year must be between 1900 and 9999"));

        verify(statsService).getWeeklyVolume(USER_ID, extremeDate, 0, null);
    }

    @Test
    void getWeeklyVolume_unacceptableAcceptHeader_returns406ProblemDetail() throws Exception {
        LocalDate weekStart = LocalDate.of(2026, 12, 14);
        WeeklyVolume weeklyVolume = new WeeklyVolume(
                weekStart,
                Instant.parse("2026-12-14T00:00:00Z"),
                Instant.parse("2026-12-21T00:00:00Z"),
                "UTC",
                0,
                List.of()
        );
        when(statsService.getWeeklyVolume(USER_ID, weekStart, 0, null)).thenReturn(weeklyVolume);

        mockMvc.perform(get("/api/v1/stats/weekly-volume")
                        .header(USER_HEADER, "1")
                        .param("weekStart", "2026-12-14")
                        .accept(MediaType.TEXT_PLAIN))
                .andExpect(status().isNotAcceptable())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(406))
                .andExpect(jsonPath("$.title").value("Not Acceptable"));
    }
}
