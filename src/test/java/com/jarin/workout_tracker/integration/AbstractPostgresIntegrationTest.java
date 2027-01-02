package com.jarin.workout_tracker.integration;

import com.jarin.workout_tracker.api.v1.dto.AbandonSessionRequest;
import com.jarin.workout_tracker.api.v1.dto.CompleteSessionRequest;
import com.jarin.workout_tracker.api.v1.dto.CreateExerciseRequest;
import com.jarin.workout_tracker.api.v1.dto.CreateUserRequest;
import com.jarin.workout_tracker.api.v1.dto.CreateWorkoutDayRequest;
import com.jarin.workout_tracker.api.v1.dto.ExerciseResponse;
import com.jarin.workout_tracker.api.v1.dto.ExerciseSetResponse;
import com.jarin.workout_tracker.api.v1.dto.LogSetRequest;
import com.jarin.workout_tracker.api.v1.dto.SessionResponse;
import com.jarin.workout_tracker.api.v1.dto.SessionSummaryResponse;
import com.jarin.workout_tracker.api.v1.dto.StartSessionRequest;
import com.jarin.workout_tracker.api.v1.dto.UserResponse;
import com.jarin.workout_tracker.api.v1.dto.WorkoutDayResponse;
import com.jarin.workout_tracker.config.UserContextInterceptor;
import com.jarin.workout_tracker.domain.EquipmentType;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClient;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.net.http.HttpClient;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Shared base class for PostgreSQL 19 Testcontainers integration tests.
 * Runs without the {@code local} Spring profile (ADR-03) and reuses a single
 * container and cached Spring ApplicationContext across all {@code *IT} classes.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureRestTestClient
@Import(AbstractPostgresIntegrationTest.PostgresContainerConfig.class)
public abstract class AbstractPostgresIntegrationTest {

    protected static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:19");
    private static final HttpClient SHARED_HTTP_CLIENT = HttpClient.newHttpClient();

    static {
        POSTGRES.start();
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class PostgresContainerConfig {
        @Bean(destroyMethod = "")
        @ServiceConnection
        PostgreSQLContainer postgresContainer() {
            return POSTGRES;
        }
    }

    @LocalServerPort
    protected int port;

    @Autowired
    protected RestTestClient restTestClient;

    @Autowired
    protected JdbcClient jdbcClient;

    @Autowired
    protected TransactionTemplate transactionTemplate;

    @BeforeEach
    void resetDatabaseState() {
        truncateAllTables();
    }

    protected void truncateAllTables() {
        jdbcClient.sql("TRUNCATE TABLE exercise_sets, workout_sessions, exercises, workout_days, users RESTART IDENTITY CASCADE")
                .update();
    }

    protected RestClient createJdkRestClient() {
        return RestClient.builder()
                .baseUrl("http://localhost:" + port)
                .requestFactory(new JdkClientHttpRequestFactory(SHARED_HTTP_CLIENT))
                .build();
    }

    protected UserResponse createUser(String name) {
        UserResponse response = restTestClient.post()
                .uri("/api/v1/users")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new CreateUserRequest(name))
                .exchange()
                .expectStatus().isCreated()
                .expectBody(UserResponse.class)
                .returnResult()
                .getResponseBody();
        assertThat(response).isNotNull();
        return response;
    }

    protected WorkoutDayResponse createWorkoutDay(Long userId, String name, int rotationOrder) {
        WorkoutDayResponse response = restTestClient.post()
                .uri("/api/v1/workout-days")
                .header(UserContextInterceptor.USER_ID_HEADER, userId.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .body(new CreateWorkoutDayRequest(name, rotationOrder))
                .exchange()
                .expectStatus().isCreated()
                .expectBody(WorkoutDayResponse.class)
                .returnResult()
                .getResponseBody();
        assertThat(response).isNotNull();
        return response;
    }

    protected ExerciseResponse createExercise(
            Long userId,
            Long workoutDayId,
            String name,
            String muscleGroup,
            EquipmentType equipmentType,
            String defaultNotes
    ) {
        ExerciseResponse response = restTestClient.post()
                .uri("/api/v1/exercises")
                .header(UserContextInterceptor.USER_ID_HEADER, userId.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .body(new CreateExerciseRequest(workoutDayId, name, muscleGroup, equipmentType, defaultNotes))
                .exchange()
                .expectStatus().isCreated()
                .expectBody(ExerciseResponse.class)
                .returnResult()
                .getResponseBody();
        assertThat(response).isNotNull();
        return response;
    }

    protected SessionResponse startSession(Long userId, Long workoutDayId, String notes) {
        SessionResponse response = restTestClient.post()
                .uri("/api/v1/sessions")
                .header(UserContextInterceptor.USER_ID_HEADER, userId.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .body(new StartSessionRequest(workoutDayId, notes))
                .exchange()
                .expectStatus().isCreated()
                .expectBody(SessionResponse.class)
                .returnResult()
                .getResponseBody();
        assertThat(response).isNotNull();
        return response;
    }

    protected ExerciseSetResponse logSet(Long userId, Long sessionId, LogSetRequest request) {
        ExerciseSetResponse response = restTestClient.post()
                .uri("/api/v1/sessions/{sessionId}/sets", sessionId)
                .header(UserContextInterceptor.USER_ID_HEADER, userId.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .exchange()
                .expectStatus().isCreated()
                .expectBody(ExerciseSetResponse.class)
                .returnResult()
                .getResponseBody();
        assertThat(response).isNotNull();
        return response;
    }

    protected SessionSummaryResponse completeSession(Long userId, Long sessionId, String notes) {
        SessionSummaryResponse response = restTestClient.patch()
                .uri("/api/v1/sessions/{sessionId}/complete", sessionId)
                .header(UserContextInterceptor.USER_ID_HEADER, userId.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .body(new CompleteSessionRequest(notes))
                .exchange()
                .expectStatus().isOk()
                .expectBody(SessionSummaryResponse.class)
                .returnResult()
                .getResponseBody();
        assertThat(response).isNotNull();
        return response;
    }

    protected SessionResponse abandonSession(Long userId, Long sessionId, String notes) {
        SessionResponse response = restTestClient.patch()
                .uri("/api/v1/sessions/{sessionId}/abandon", sessionId)
                .header(UserContextInterceptor.USER_ID_HEADER, userId.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .body(new AbandonSessionRequest(notes))
                .exchange()
                .expectStatus().isOk()
                .expectBody(SessionResponse.class)
                .returnResult()
                .getResponseBody();
        assertThat(response).isNotNull();
        return response;
    }

    protected void setSessionTimestamps(Long sessionId, Instant startedAt, Instant completedAt) {
        jdbcClient.sql("""
                        UPDATE workout_sessions
                        SET started_at = :startedAt,
                            completed_at = :completedAt
                        WHERE id = :sessionId
                        """)
                .param("startedAt", startedAt.atOffset(ZoneOffset.UTC))
                .param("completedAt", completedAt == null ? null : completedAt.atOffset(ZoneOffset.UTC))
                .param("sessionId", sessionId)
                .update();
    }
}
