package com.jarin.workout_tracker.config;

import com.jarin.workout_tracker.exception.InvalidRequestException;
import com.jarin.workout_tracker.exception.ResourceNotFoundException;
import com.jarin.workout_tracker.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.jspecify.annotations.NonNull;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

public class UserContextInterceptor implements HandlerInterceptor {

    public static final String USER_ID_HEADER = "X-User-Id";
    public static final String USER_ID_ATTRIBUTE = "currentUserId";

    private final UserService userService;

    public UserContextInterceptor(UserService userService) {
        this.userService = userService;
    }

    @Override
    public boolean preHandle(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull Object handler
    ) {
        // Let non-controller handlers (e.g., unknown /api/v1/* routes -> 404 NoResourceFoundException) pass through.
        if (!(handler instanceof HandlerMethod)) {
            return true;
        }

        String rawUserId = request.getHeader(USER_ID_HEADER);
        if (rawUserId == null || rawUserId.isBlank()) {
            throw new InvalidRequestException("Header '" + USER_ID_HEADER + "' is required and must be a positive integer.");
        }

        String trimmedUserId = rawUserId.trim();
        if (!trimmedUserId.matches("\\d+")) {
            throw new InvalidRequestException("Header '" + USER_ID_HEADER + "' must be a positive integer.");
        }

        final long userId;
        try {
            userId = Long.parseLong(trimmedUserId);
        } catch (NumberFormatException ex) {
            throw new InvalidRequestException("Header '" + USER_ID_HEADER + "' must be a positive integer.");
        }

        if (userId <= 0) {
            throw new InvalidRequestException("Header '" + USER_ID_HEADER + "' must be a positive integer.");
        }

        if (!userService.existsById(userId)) {
            throw new ResourceNotFoundException("User not found for id: " + userId);
        }

        request.setAttribute(USER_ID_ATTRIBUTE, userId);
        return true;
    }
}
