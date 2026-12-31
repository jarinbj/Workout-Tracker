package com.jarin.workout_tracker.repository;

import com.jarin.workout_tracker.domain.User;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public class UserRepository {

    private final JdbcClient jdbcClient;

    public UserRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public List<User> findAllOrderById() {
        String sql = """
                SELECT id, name, created_at
                FROM users
                ORDER BY id ASC
                """;
        return jdbcClient.sql(sql)
                .query(User.class)
                .list();
    }

    public boolean existsById(Long id) {
        String sql = """
                SELECT EXISTS (SELECT 1 FROM users WHERE id = :id)
                """;
        return jdbcClient.sql(sql)
                .param("id", id)
                .query(Boolean.class)
                .single();
    }

    public Optional<User> findByIdForUpdate(Long id) {
        String sql = """
                SELECT id, name, created_at
                FROM users
                WHERE id = :id
                FOR UPDATE
                """;
        return jdbcClient.sql(sql)
                .param("id", id)
                .query(User.class)
                .optional();
    }

    public User createUser(String name) {
        String sql = """
                INSERT INTO users (name)
                VALUES (:name)
                RETURNING id, name, created_at
                """;
        return jdbcClient.sql(sql)
                .param("name", name)
                .query(User.class)
                .single();
    }

    public User updateUserName(Long id, String name) {
        String sql = """
                UPDATE users
                SET name = :name
                WHERE id = :id
                RETURNING id, name, created_at
                """;
        return jdbcClient.sql(sql)
                .param("id", id)
                .param("name", name)
                .query(User.class)
                .single();
    }
}
