package com.jarin.workout_tracker.repository;

import com.jarin.workout_tracker.domain.WorkoutDay;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public class WorkoutDayRepository {

    private final JdbcClient jdbcClient;

    public WorkoutDayRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public List<WorkoutDay> findAllActive(Long userId) {
        String sql = """
                SELECT id, name, rotation_order, is_active
                FROM workout_days
                WHERE user_id = :userId
                  AND is_active = TRUE
                ORDER BY rotation_order ASC
                """;
        return jdbcClient.sql(sql)
                .param("userId", userId)
                .query(WorkoutDay.class)
                .list();
    }

    public List<WorkoutDay> findAll(Long userId) {
        String sql = """
                SELECT id, name, rotation_order, is_active
                FROM workout_days
                WHERE user_id = :userId
                ORDER BY rotation_order ASC
                """;
        return jdbcClient.sql(sql)
                .param("userId", userId)
                .query(WorkoutDay.class)
                .list();
    }

    public boolean existsActiveById(Long userId, Long id) {
        String sql = """
                SELECT EXISTS (
                    SELECT 1
                    FROM workout_days
                    WHERE id = :id
                      AND user_id = :userId
                      AND is_active = TRUE
                )
                """;
        return jdbcClient.sql(sql)
                .param("id", id)
                .param("userId", userId)
                .query(Boolean.class)
                .single();
    }

    public Optional<WorkoutDay> findById(Long userId, Long id) {
        String sql = """
                SELECT id, name, rotation_order, is_active
                FROM workout_days
                WHERE id = :id
                  AND user_id = :userId
                """;
        return jdbcClient.sql(sql)
                .param("id", id)
                .param("userId", userId)
                .query(WorkoutDay.class)
                .optional();
    }

    public Optional<WorkoutDay> findActiveById(Long userId, Long id) {
        String sql = """
                SELECT id, name, rotation_order, is_active
                FROM workout_days
                WHERE id = :id
                  AND user_id = :userId
                  AND is_active = TRUE
                """;
        return jdbcClient.sql(sql)
                .param("id", id)
                .param("userId", userId)
                .query(WorkoutDay.class)
                .optional();
    }

    public Optional<WorkoutDay> findByIdForUpdate(Long userId, Long id) {
        String sql = """
                SELECT id, name, rotation_order, is_active
                FROM workout_days
                WHERE id = :id
                  AND user_id = :userId
                FOR UPDATE
                """;
        return jdbcClient.sql(sql)
                .param("id", id)
                .param("userId", userId)
                .query(WorkoutDay.class)
                .optional();
    }

    public WorkoutDay updateWorkoutDay(Long userId, Long id, String name, int rotationOrder, boolean isActive) {
        String sql = """
                UPDATE workout_days
                SET name = :name,
                    rotation_order = :rotationOrder,
                    is_active = :isActive
                WHERE id = :id
                  AND user_id = :userId
                RETURNING id, name, rotation_order, is_active
                """;
        return jdbcClient.sql(sql)
                .param("id", id)
                .param("userId", userId)
                .param("name", name)
                .param("rotationOrder", rotationOrder)
                .param("isActive", isActive)
                .query(WorkoutDay.class)
                .single();
    }

    public WorkoutDay createWorkoutDay(Long userId, String name, int rotationOrder) {
        String sql = """
                INSERT INTO workout_days (user_id, name, rotation_order)
                VALUES (:userId, :name, :rotationOrder)
                RETURNING id, name, rotation_order, is_active
                """;
        return jdbcClient.sql(sql)
                .param("userId", userId)
                .param("name", name)
                .param("rotationOrder", rotationOrder)
                .query(WorkoutDay.class)
                .single();
    }
}
