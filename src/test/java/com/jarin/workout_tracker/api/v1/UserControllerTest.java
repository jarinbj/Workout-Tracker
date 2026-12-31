package com.jarin.workout_tracker.api.v1;

import com.jarin.workout_tracker.domain.User;
import com.jarin.workout_tracker.exception.DuplicateResourceException;
import com.jarin.workout_tracker.exception.GlobalExceptionHandler;
import com.jarin.workout_tracker.exception.ResourceNotFoundException;
import com.jarin.workout_tracker.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.hamcrest.Matchers.endsWith;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(UserController.class)
@Import(GlobalExceptionHandler.class)
class UserControllerTest {

    private static final Instant CREATED_AT = Instant.parse("2026-12-30T12:00:00Z");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserService userService;

    @Test
    void listUsers_withoutUserHeader_returnsEmptyArrayWhenNoUsersExist() throws Exception {
        when(userService.listUsers()).thenReturn(List.of());

        mockMvc.perform(get("/api/v1/users"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$.length()").value(0));

        verify(userService).listUsers();
        verify(userService, never()).existsById(anyLong());
    }

    @Test
    void listUsers_withoutUserHeader_returnsOrderedUsers() throws Exception {
        when(userService.listUsers()).thenReturn(List.of(
                new User(1L, "Jarin", CREATED_AT),
                new User(2L, "Alex", CREATED_AT.plusSeconds(30))
        ));

        mockMvc.perform(get("/api/v1/users"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].name").value("Jarin"))
                .andExpect(jsonPath("$[0].createdAt").value("2026-12-30T12:00:00Z"))
                .andExpect(jsonPath("$[1].id").value(2))
                .andExpect(jsonPath("$[1].name").value("Alex"));

        verify(userService).listUsers();
        verify(userService, never()).existsById(anyLong());
    }

    @Test
    void createUser_withoutUserHeader_returnsCreatedWithLocation() throws Exception {
        when(userService.createUser("Jarin")).thenReturn(new User(1L, "Jarin", CREATED_AT));

        mockMvc.perform(post("/api/v1/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"Jarin\"}"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/api/v1/users/1")))
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.name").value("Jarin"))
                .andExpect(jsonPath("$.createdAt").value("2026-12-30T12:00:00Z"));

        verify(userService).createUser("Jarin");
    }

    @Test
    void createUser_blankOrOversizedName_returnsBadRequestProblemDetail() throws Exception {
        mockMvc.perform(post("/api/v1/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"   \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Validation Failed"))
                .andExpect(jsonPath("$.errors.name").exists());

        String oversized = "a".repeat(81);
        mockMvc.perform(post("/api/v1/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"" + oversized + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Validation Failed"))
                .andExpect(jsonPath("$.errors.name").exists());

        verifyNoInteractions(userService);
    }

    @Test
    void createUser_duplicateName_returnsConflictProblemDetail() throws Exception {
        when(userService.createUser("Jarin"))
                .thenThrow(new DuplicateResourceException("User 'Jarin' already exists."));

        mockMvc.perform(post("/api/v1/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"Jarin\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Conflict"))
                .andExpect(jsonPath("$.detail").value("User 'Jarin' already exists."));
    }

    @Test
    void updateUser_withoutUserHeader_renamesAndReturnsOk() throws Exception {
        when(userService.updateUser(1L, "Jarin J")).thenReturn(new User(1L, "Jarin J", CREATED_AT));

        mockMvc.perform(patch("/api/v1/users/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"Jarin J\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.name").value("Jarin J"));

        verify(userService).updateUser(1L, "Jarin J");
        verify(userService, never()).existsById(anyLong());
    }

    @Test
    void updateUser_missingUser_returnsNotFoundProblemDetail() throws Exception {
        when(userService.updateUser(99L, "Alex"))
                .thenThrow(new ResourceNotFoundException("User not found for id: 99"));

        mockMvc.perform(patch("/api/v1/users/99")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"Alex\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Resource Not Found"))
                .andExpect(jsonPath("$.detail").value("User not found for id: 99"));
    }

    @Test
    void updateUser_blankName_returnsBadRequestProblemDetail() throws Exception {
        mockMvc.perform(patch("/api/v1/users/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Validation Failed"))
                .andExpect(jsonPath("$.errors.name").exists());

        verifyNoInteractions(userService);
    }

    @Test
    void updateUser_duplicateName_returnsConflictProblemDetail() throws Exception {
        when(userService.updateUser(2L, "Jarin"))
                .thenThrow(new DuplicateResourceException("User 'Jarin' already exists."));

        mockMvc.perform(patch("/api/v1/users/2")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"Jarin\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Conflict"))
                .andExpect(jsonPath("$.detail").value("User 'Jarin' already exists."));
    }
}
