package com.jarin.workout_tracker.integration;

import com.jarin.workout_tracker.api.v1.dto.ExerciseResponse;
import com.jarin.workout_tracker.api.v1.dto.UserResponse;
import com.jarin.workout_tracker.api.v1.dto.WorkoutDayResponse;
import com.jarin.workout_tracker.domain.EquipmentType;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FlywayMigrationIT extends AbstractPostgresIntegrationTest {

    @Test
    void cleanV1ToV2MigrationStartsEmptyAndExcludesLocalSeed() throws Exception {
        // Verify Spring Boot ran only versioned migrations (V1, V2) with zero failed entries
        // and did NOT run db/local/R__seed_rotation.sql (ADR-03).
        List<String> executedScripts = jdbcClient.sql("""
                        SELECT script
                        FROM flyway_schema_history
                        ORDER BY installed_rank ASC
                        """)
                .query(String.class)
                .list();
        Long failedCount = jdbcClient.sql("""
                        SELECT COUNT(*)
                        FROM flyway_schema_history
                        WHERE success = FALSE
                        """)
                .query(Long.class)
                .single();

        assertThat(executedScripts).containsExactly("V1__init.sql", "V2__add_users.sql");
        assertThat(failedCount).isZero();

        // Verify the HTTP API reports an empty household user list on a clean DB.
        UserResponse[] users = restTestClient.get()
                .uri("/api/v1/users")
                .exchange()
                .expectStatus().isOk()
                .expectBody(UserResponse[].class)
                .returnResult()
                .getResponseBody();

        assertThat(users).isEmpty();

        // Also run a fresh V1 -> V2 migration in an isolated database inside the same postgres:19 container
        // so this check is 100% independent of test class execution order.
        String tempDb = "flyway_clean_v1_v2_test";
        createTempDatabase(tempDb);
        try {
            String tempUrl = jdbcUrlForDatabase(tempDb);
            Flyway.configure()
                    .dataSource(tempUrl, POSTGRES.getUsername(), POSTGRES.getPassword())
                    .locations("classpath:db/migration")
                    .load()
                    .migrate();

            try (Connection conn = DriverManager.getConnection(tempUrl, POSTGRES.getUsername(), POSTGRES.getPassword());
                 Statement stmt = conn.createStatement()) {
                assertThat(querySingleLong(stmt, "SELECT COUNT(*) FROM users")).isZero();
                assertThat(querySingleLong(stmt, "SELECT COUNT(*) FROM workout_days")).isZero();
                assertThat(querySingleLong(stmt, "SELECT COUNT(*) FROM exercises")).isZero();
                assertThat(querySingleLong(stmt, "SELECT COUNT(*) FROM workout_sessions")).isZero();
                assertThat(querySingleLong(stmt, "SELECT COUNT(*) FROM exercise_sets")).isZero();
            }
        } finally {
            dropTempDatabase(tempDb);
        }
    }

    @Test
    void populatedV1ToV2UpgradeBackfillsDefaultUserAndSyncsSequence() throws Exception {
        String tempDb = "flyway_populated_v1_v2_test";
        createTempDatabase(tempDb);
        try {
            String tempUrl = jdbcUrlForDatabase(tempDb);

            // 1. Migrate to V1 only.
            Flyway.configure()
                    .dataSource(tempUrl, POSTGRES.getUsername(), POSTGRES.getPassword())
                    .locations("classpath:db/migration")
                    .target("1")
                    .load()
                    .migrate();

            // 2. Populate pre-V2 rows across all V1 tables.
            try (Connection conn = DriverManager.getConnection(tempUrl, POSTGRES.getUsername(), POSTGRES.getPassword());
                 Statement stmt = conn.createStatement()) {
                long day1Id = querySingleLong(stmt, """
                        INSERT INTO workout_days (name, rotation_order)
                        VALUES ('Chest & Triceps', 1)
                        RETURNING id
                        """);
                long day2Id = querySingleLong(stmt, """
                        INSERT INTO workout_days (name, rotation_order)
                        VALUES ('Back & Biceps', 2)
                        RETURNING id
                        """);
                long exerciseId = querySingleLong(stmt, String.format("""
                        INSERT INTO exercises (workout_day_id, name, muscle_group, equipment_type)
                        VALUES (%d, 'Chest Press Machine', 'Chest', 'MACHINE')
                        RETURNING id
                        """, day1Id));
                long sessionId = querySingleLong(stmt, String.format("""
                        INSERT INTO workout_sessions (workout_day_id, status, started_at, completed_at)
                        VALUES (%d, 'COMPLETED', TIMESTAMPTZ '2026-03-01T15:00:00Z', TIMESTAMPTZ '2026-03-01T15:45:00Z')
                        RETURNING id
                        """, day1Id));
                stmt.executeUpdate(String.format("""
                        INSERT INTO exercise_sets (session_id, exercise_id, set_number, weight_lbs, reps)
                        VALUES (%d, %d, 1, 135.00, 10)
                        """, sessionId, exerciseId));
                assertThat(day2Id).isPositive();
            }

            // 3. Run V2 in-place upgrade.
            Flyway.configure()
                    .dataSource(tempUrl, POSTGRES.getUsername(), POSTGRES.getPassword())
                    .locations("classpath:db/migration")
                    .load()
                    .migrate();

            // 4. Verify backfill, sequence sync, and per-user workout_days uniqueness.
            try (Connection conn = DriverManager.getConnection(tempUrl, POSTGRES.getUsername(), POSTGRES.getPassword());
                 Statement stmt = conn.createStatement()) {
                long defaultUserId = querySingleLong(stmt, "SELECT id FROM users WHERE name = 'Default User'");
                assertThat(querySingleLong(stmt, "SELECT COUNT(*) FROM users")).isEqualTo(1L);

                assertThat(querySingleLong(stmt,
                        "SELECT COUNT(*) FROM workout_days WHERE user_id = " + defaultUserId)).isEqualTo(2L);
                assertThat(querySingleLong(stmt,
                        "SELECT COUNT(*) FROM exercises WHERE user_id = " + defaultUserId)).isEqualTo(1L);
                assertThat(querySingleLong(stmt,
                        "SELECT COUNT(*) FROM workout_sessions WHERE user_id = " + defaultUserId)).isEqualTo(1L);
                assertThat(querySingleLong(stmt, "SELECT COUNT(*) FROM exercise_sets")).isEqualTo(1L);

                // Verify users_id_seq was synced by inserting a new user without explicit id.
                long secondUserId = querySingleLong(stmt, """
                        INSERT INTO users (name)
                        VALUES ('Second User')
                        RETURNING id
                        """);
                assertThat(secondUserId).isGreaterThan(defaultUserId);

                // Verify V2 replaced global uniqueness with per-user uniqueness on workout_days.
                long secondUserDayId = querySingleLong(stmt, String.format("""
                        INSERT INTO workout_days (user_id, name, rotation_order)
                        VALUES (%d, 'Chest & Triceps', 1)
                        RETURNING id
                        """, secondUserId));
                assertThat(secondUserDayId).isPositive();
            }
        } finally {
            dropTempDatabase(tempDb);
        }
    }

    @Test
    void compositeForeignKeysRejectCrossUserReferencesAtDatabaseLayer() {
        UserResponse userA = createUser("Alice");
        UserResponse userB = createUser("Bob");

        WorkoutDayResponse dayA = createWorkoutDay(userA.id(), "Push", 1);
        ExerciseResponse exerciseA = createExercise(
                userA.id(),
                dayA.id(),
                "Chest Press",
                "Chest",
                EquipmentType.MACHINE,
                "Pin 4"
        );

        // User B cannot attach a new exercise to User A's workout day.
        assertThatThrownBy(() -> jdbcClient.sql("""
                        INSERT INTO exercises (user_id, workout_day_id, name, muscle_group, equipment_type)
                        VALUES (:userId, :workoutDayId, 'Cross-Tenant Press', 'Chest', 'MACHINE')
                        """)
                .param("userId", userB.id())
                .param("workoutDayId", dayA.id())
                .update())
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("exercises_workout_day_user_fk");

        // User B cannot start a session referencing User A's workout day.
        assertThatThrownBy(() -> jdbcClient.sql("""
                        INSERT INTO workout_sessions (user_id, workout_day_id)
                        VALUES (:userId, :workoutDayId)
                        """)
                .param("userId", userB.id())
                .param("workoutDayId", dayA.id())
                .update())
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("workout_sessions_workout_day_user_fk");

        // Reassigning an existing exercise to another user without changing workout_day_id is also blocked.
        assertThatThrownBy(() -> jdbcClient.sql("""
                        UPDATE exercises
                        SET user_id = :otherUserId
                        WHERE id = :exerciseId
                        """)
                .param("otherUserId", userB.id())
                .param("exerciseId", exerciseA.id())
                .update())
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("exercises_workout_day_user_fk");
    }

    private void createTempDatabase(String dbName) throws Exception {
        try (Connection conn = DriverManager.getConnection(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
             Statement stmt = conn.createStatement()) {
            stmt.execute("DROP DATABASE IF EXISTS " + dbName + " WITH (FORCE)");
            stmt.execute("CREATE DATABASE " + dbName);
        }
    }

    private void dropTempDatabase(String dbName) throws Exception {
        try (Connection conn = DriverManager.getConnection(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
             Statement stmt = conn.createStatement()) {
            stmt.execute("DROP DATABASE IF EXISTS " + dbName + " WITH (FORCE)");
        }
    }

    private String jdbcUrlForDatabase(String dbName) {
        return String.format("jdbc:postgresql://%s:%d/%s",
                POSTGRES.getHost(), POSTGRES.getFirstMappedPort(), dbName);
    }

    private long querySingleLong(Statement stmt, String sql) throws Exception {
        try (ResultSet rs = stmt.executeQuery(sql)) {
            assertThat(rs.next()).isTrue();
            return rs.getLong(1);
        }
    }
}
