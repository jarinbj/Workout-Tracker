package com.jarin.workout_tracker.repository;

import com.jarin.workout_tracker.domain.EquipmentType;
import com.jarin.workout_tracker.domain.Exercise;
import com.jarin.workout_tracker.domain.ExerciseCatalogItem;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public class ExerciseRepository {

    private final JdbcClient jdbcClient;

    public ExerciseRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public Exercise createExercise(
            Long userId,
            Long workoutDayId,
            String name,
            String muscleGroup,
            EquipmentType equipmentType,
            String defaultNotes
    ) {
        String sql = """
                INSERT INTO exercises (user_id, workout_day_id, name, muscle_group, equipment_type, default_notes)
                VALUES (:userId, :workoutDayId, :name, :muscleGroup, :equipmentType, :defaultNotes)
                RETURNING id, workout_day_id, name, muscle_group, equipment_type, default_notes, is_active
                """;
        return jdbcClient.sql(sql)
                .param("userId", userId)
                .param("workoutDayId", workoutDayId)
                .param("name", name)
                .param("muscleGroup", muscleGroup)
                .param("equipmentType", equipmentType.name())
                .param("defaultNotes", defaultNotes)
                .query(Exercise.class)
                .single();
    }

    public boolean existsActiveById(Long userId, Long id) {
        String sql = """
                SELECT EXISTS (
                    SELECT 1
                    FROM exercises e
                    JOIN workout_days wd ON wd.id = e.workout_day_id
                    WHERE e.id = :id
                      AND e.user_id = :userId
                      AND wd.user_id = :userId
                      AND e.is_active = TRUE
                      AND wd.is_active = TRUE
                )
                """;
        return jdbcClient.sql(sql)
                .param("id", id)
                .param("userId", userId)
                .query(Boolean.class)
                .single();
    }

    public Optional<Exercise> findByIdForUpdate(Long userId, Long id) {
        String sql = """
                SELECT id, workout_day_id, name, muscle_group, equipment_type, default_notes, is_active
                FROM exercises
                WHERE id = :id
                  AND user_id = :userId
                FOR UPDATE
                """;
        return jdbcClient.sql(sql)
                .param("id", id)
                .param("userId", userId)
                .query(Exercise.class)
                .optional();
    }

    public Exercise updateExercise(
            Long userId,
            Long id,
            Long workoutDayId,
            String name,
            String muscleGroup,
            EquipmentType equipmentType,
            String defaultNotes,
            boolean isActive
    ) {
        String sql = """
                UPDATE exercises
                SET workout_day_id = :workoutDayId,
                    name = :name,
                    muscle_group = :muscleGroup,
                    equipment_type = :equipmentType,
                    default_notes = :defaultNotes,
                    is_active = :isActive
                WHERE id = :id
                  AND user_id = :userId
                RETURNING id, workout_day_id, name, muscle_group, equipment_type, default_notes, is_active
                """;
        return jdbcClient.sql(sql)
                .param("id", id)
                .param("userId", userId)
                .param("workoutDayId", workoutDayId)
                .param("name", name)
                .param("muscleGroup", muscleGroup)
                .param("equipmentType", equipmentType.name())
                .param("defaultNotes", defaultNotes)
                .param("isActive", isActive)
                .query(Exercise.class)
                .single();
    }

    public Optional<Exercise> findActiveById(Long userId, Long id) {
        String sql = """
                SELECT e.id, e.workout_day_id, e.name, e.muscle_group, e.equipment_type, e.default_notes, e.is_active
                FROM exercises e
                JOIN workout_days wd ON wd.id = e.workout_day_id
                WHERE e.id = :id
                  AND e.user_id = :userId
                  AND wd.user_id = :userId
                  AND e.is_active = TRUE
                  AND wd.is_active = TRUE
                """;
        return jdbcClient.sql(sql)
                .param("id", id)
                .param("userId", userId)
                .query(Exercise.class)
                .optional();
    }

    public List<Exercise> findAllActiveByWorkoutDayId(Long userId, Long workoutDayId) {
        String sql = """
                SELECT id, workout_day_id, name, muscle_group, equipment_type, default_notes, is_active
                FROM exercises
                WHERE user_id = :userId
                  AND is_active = TRUE
                  AND workout_day_id = :workoutDayId
                ORDER BY id ASC
                """;
        return jdbcClient.sql(sql)
                .param("userId", userId)
                .param("workoutDayId", workoutDayId)
                .query(Exercise.class)
                .list();
    }

    public List<ExerciseCatalogItem> findAllActiveWithWorkoutDay(Long userId) {
        String sql = """
                SELECT e.id,
                       e.workout_day_id,
                       wd.name AS workout_day_name,
                       wd.is_active AS workout_day_is_active,
                       e.name,
                       e.muscle_group,
                       e.equipment_type,
                       e.default_notes,
                       e.is_active
                FROM exercises e
                JOIN workout_days wd ON wd.id = e.workout_day_id
                WHERE e.user_id = :userId
                  AND wd.user_id = :userId
                  AND e.is_active = TRUE
                  AND wd.is_active = TRUE
                ORDER BY wd.rotation_order ASC, e.name ASC
                """;
        return jdbcClient.sql(sql)
                .param("userId", userId)
                .query(ExerciseCatalogItem.class)
                .list();
    }

    public List<ExerciseCatalogItem> findAllWithWorkoutDay(Long userId) {
        String sql = """
                SELECT e.id,
                       e.workout_day_id,
                       wd.name AS workout_day_name,
                       wd.is_active AS workout_day_is_active,
                       e.name,
                       e.muscle_group,
                       e.equipment_type,
                       e.default_notes,
                       e.is_active
                FROM exercises e
                JOIN workout_days wd ON wd.id = e.workout_day_id
                WHERE e.user_id = :userId
                  AND wd.user_id = :userId
                ORDER BY wd.rotation_order ASC, e.name ASC
                """;
        return jdbcClient.sql(sql)
                .param("userId", userId)
                .query(ExerciseCatalogItem.class)
                .list();
    }
}
