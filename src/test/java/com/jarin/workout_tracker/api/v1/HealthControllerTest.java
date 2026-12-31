package com.jarin.workout_tracker.api.v1;

import com.jarin.workout_tracker.service.UserService;
import org.junit.jupiter.api.Test;
import org.mockito.Answers;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(HealthController.class)
class HealthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean(answers = Answers.RETURNS_DEEP_STUBS)
    private JdbcClient jdbcClient;

    @MockitoBean
    private UserService userService;

    @Test
    void checkService_databaseReturnsOne_returnsOkUpWithoutUserHeader() throws Exception {
        when(jdbcClient.sql("SELECT 1").query(Integer.class).single()).thenReturn(1);

        mockMvc.perform(get("/api/v1/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.database").value("UP"));

        verifyNoInteractions(userService);
    }

    @Test
    void checkService_databaseThrowsDataAccessException_returnsServiceUnavailableDown() throws Exception {
        when(jdbcClient.sql("SELECT 1").query(Integer.class).single())
                .thenThrow(new DataAccessResourceFailureException("Connection refused"));

        mockMvc.perform(get("/api/v1/health"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value("DOWN"))
                .andExpect(jsonPath("$.database").value("DOWN"));

        verifyNoInteractions(userService);
    }

    @Test
    void checkService_databaseReturnsUnexpectedValue_returnsServiceUnavailableDown() throws Exception {
        when(jdbcClient.sql("SELECT 1").query(Integer.class).single()).thenReturn(0);

        mockMvc.perform(get("/api/v1/health"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value("DOWN"))
                .andExpect(jsonPath("$.database").value("DOWN"));

        verifyNoInteractions(userService);
    }
}
