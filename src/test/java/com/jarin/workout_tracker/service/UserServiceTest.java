package com.jarin.workout_tracker.service;

import com.jarin.workout_tracker.domain.User;
import com.jarin.workout_tracker.exception.DuplicateResourceException;
import com.jarin.workout_tracker.exception.InvalidRequestException;
import com.jarin.workout_tracker.exception.ResourceNotFoundException;
import com.jarin.workout_tracker.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    private static final Instant CREATED_AT = Instant.parse("2026-12-30T12:00:00Z");

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private UserService userService;

    @Test
    void listUsers_returnsEmptyListOnFreshDatabase() {
        when(userRepository.findAllOrderById()).thenReturn(List.of());

        List<User> users = userService.listUsers();

        assertTrue(users.isEmpty());
        verify(userRepository).findAllOrderById();
    }

    @Test
    void listUsers_returnsUsersOrderedById() {
        List<User> expected = List.of(
                new User(1L, "Jarin", CREATED_AT),
                new User(2L, "Alex", CREATED_AT.plusSeconds(60))
        );
        when(userRepository.findAllOrderById()).thenReturn(expected);

        List<User> actual = userService.listUsers();

        assertEquals(expected, actual);
        verify(userRepository).findAllOrderById();
    }

    @Test
    void existsById_delegatesToRepository() {
        when(userRepository.existsById(1L)).thenReturn(true);
        when(userRepository.existsById(99L)).thenReturn(false);

        assertTrue(userService.existsById(1L));
        assertFalse(userService.existsById(99L));
    }

    @Test
    void createUser_trimsNameAndReturnsCreatedUser() {
        User created = new User(1L, "Jarin", CREATED_AT);
        when(userRepository.createUser("Jarin")).thenReturn(created);

        User actual = userService.createUser("   Jarin   ");

        assertEquals(created, actual);
        verify(userRepository).createUser("Jarin");
    }

    @Test
    void createUser_blankNullOrOversizedName_throwsInvalidRequest() {
        assertThrows(InvalidRequestException.class, () -> userService.createUser(null));
        assertThrows(InvalidRequestException.class, () -> userService.createUser("   "));
        assertThrows(InvalidRequestException.class, () -> userService.createUser("a".repeat(81)));

        verifyNoInteractions(userRepository);
    }

    @Test
    void createUser_duplicateName_throwsDuplicateResource() {
        when(userRepository.createUser("Jarin")).thenThrow(new DuplicateKeyException("users_name_key"));

        assertThrows(DuplicateResourceException.class, () -> userService.createUser("  Jarin  "));
        verify(userRepository).createUser("Jarin");
    }

    @Test
    void updateUser_locksAndRenamesUser() {
        User existing = new User(1L, "Jarin", CREATED_AT);
        User updated = new User(1L, "Jarin J", CREATED_AT);
        when(userRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(existing));
        when(userRepository.updateUserName(1L, "Jarin J")).thenReturn(updated);

        User actual = userService.updateUser(1L, "  Jarin J  ");

        assertEquals(updated, actual);
        verify(userRepository).findByIdForUpdate(1L);
        verify(userRepository).updateUserName(1L, "Jarin J");
    }

    @Test
    void updateUser_missingUser_throwsResourceNotFound() {
        when(userRepository.findByIdForUpdate(99L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> userService.updateUser(99L, "Alex"));
        verify(userRepository, never()).updateUserName(anyLong(), any());
    }

    @Test
    void updateUser_duplicateName_throwsDuplicateResource() {
        User existing = new User(2L, "Alex", CREATED_AT);
        when(userRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(existing));
        when(userRepository.updateUserName(2L, "Jarin")).thenThrow(new DuplicateKeyException("users_name_key"));

        assertThrows(DuplicateResourceException.class, () -> userService.updateUser(2L, "Jarin"));
    }

    @Test
    void updateUser_blankOrOversizedName_throwsInvalidRequest() {
        assertThrows(InvalidRequestException.class, () -> userService.updateUser(1L, "   "));
        assertThrows(InvalidRequestException.class, () -> userService.updateUser(1L, "a".repeat(81)));

        verifyNoInteractions(userRepository);
    }
}
