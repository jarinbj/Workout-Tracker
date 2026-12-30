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

    public List<WorkoutDay> findAllActive() {
        String sql = """
                SELECT id, name, rotation_order, is_active
                FROM workout_days
                WHERE is_active = TRUE
                ORDER BY rotation_order
                """;
        return jdbcClient.sql(sql)
                .query(WorkoutDay.class)
                .list();
    }

    public boolean existsActiveById(Long id) {
        String sql = """
                SELECT EXISTS (SELECT 1 FROM workout_days WHERE id = :id AND is_active = TRUE)
                """;
        return jdbcClient.sql(sql)
                .param("id", id)
                .query(Boolean.class)
                .single();
    }

    public Optional<WorkoutDay> findById(Long id)
    {
        String sql = """
                SELECT id, name, rotation_order, is_active FROM workout_days WHERE id = :id
                """;
        return jdbcClient.sql(sql)
                .param("id", id)
                .query(WorkoutDay.class)
                .optional();
    }

    public Optional<WorkoutDay> findActiveById(Long id)
    {
        String sql = """
                SELECT id, name, rotation_order, is_active FROM workout_days WHERE id = :id AND is_active = TRUE
                """;
        return jdbcClient.sql(sql)
                .param("id", id)
                .query(WorkoutDay.class)
                .optional();
    }

    public Optional<WorkoutDay> findByIdForUpdate(Long id) {
        String sql = """
                SELECT id, name, rotation_order, is_active
                FROM workout_days
                WHERE id = :id
                FOR UPDATE
                """;
        return jdbcClient.sql(sql)
                .param("id", id)
                .query(WorkoutDay.class)
                .optional();
    }

    public WorkoutDay updateWorkoutDay(Long id, String name, int rotationOrder, boolean isActive) {
        String sql = """
                UPDATE workout_days
                SET name = :name,
                    rotation_order = :rotationOrder,
                    is_active = :isActive
                WHERE id = :id
                RETURNING id, name, rotation_order, is_active
                """;
        return jdbcClient.sql(sql)
                .param("id", id)
                .param("name", name)
                .param("rotationOrder", rotationOrder)
                .param("isActive", isActive)
                .query(WorkoutDay.class)
                .single();
    }

    public WorkoutDay createWorkoutDay(String name, int rotationOrder) {
        String sql = """
                INSERT INTO workout_days (name, rotation_order)
                VALUES (:name, :rotationOrder)
                RETURNING id, name, rotation_order, is_active
                """;
        return jdbcClient.sql(sql)
                .param("name", name)
                .param("rotationOrder", rotationOrder)
                .query(WorkoutDay.class)
                .single();
    }
}