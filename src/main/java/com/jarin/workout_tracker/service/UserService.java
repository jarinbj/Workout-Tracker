package com.jarin.workout_tracker.service;

import com.jarin.workout_tracker.domain.User;
import com.jarin.workout_tracker.exception.DuplicateResourceException;
import com.jarin.workout_tracker.exception.InvalidRequestException;
import com.jarin.workout_tracker.exception.ResourceNotFoundException;
import com.jarin.workout_tracker.repository.UserRepository;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class UserService {

    private static final int MAX_NAME_LENGTH = 80;

    private final UserRepository userRepository;

    public UserService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public List<User> listUsers() {
        return userRepository.findAllOrderById();
    }

    @Transactional(readOnly = true)
    public boolean existsById(Long id) {
        return userRepository.existsById(id);
    }

    public User createUser(String name) {
        String trimmedName = normalizeName(name);
        try {
            return userRepository.createUser(trimmedName);
        } catch (DuplicateKeyException e) {
            throw new DuplicateResourceException("User '" + trimmedName + "' already exists.");
        }
    }

    @Transactional
    public User updateUser(Long id, String name) {
        String trimmedName = normalizeName(name);
        userRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found for id: " + id));
        try {
            return userRepository.updateUserName(id, trimmedName);
        } catch (DuplicateKeyException e) {
            throw new DuplicateResourceException("User '" + trimmedName + "' already exists.");
        }
    }

    private String normalizeName(String name) {
        if (name == null || name.isBlank()) {
            throw new InvalidRequestException("User name must not be blank.");
        }
        String trimmed = name.trim();
        if (trimmed.length() > MAX_NAME_LENGTH) {
            throw new InvalidRequestException("User name must be at most " + MAX_NAME_LENGTH + " characters.");
        }
        return trimmed;
    }
}
