package com.jarin.workout_tracker.config;

import com.jarin.workout_tracker.api.v1.WorkoutDayController;
import com.jarin.workout_tracker.domain.WorkoutDay;
import com.jarin.workout_tracker.exception.GlobalExceptionHandler;
import com.jarin.workout_tracker.service.UserService;
import com.jarin.workout_tracker.service.WorkoutDayService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.web.server.MimeMappings;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.boot.web.server.servlet.ConfigurableServletWebServerFactory;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(WorkoutDayController.class)
@Import({SpaWebMvcConfig.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = "spring.web.resources.static-locations=classpath:/spa-test-static/")
class SpaRoutingTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private WebServerFactoryCustomizer<ConfigurableServletWebServerFactory> webManifestMimeTypeCustomizer;

    @MockitoBean
    private WorkoutDayService workoutDayService;

    @MockitoBean
    private UserService userService;

    @Test
    void rootForwardsToIndexHtml_andDeepSpaRoutesServeIndexHtmlWithNoStoreAndNoLastModified() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(forwardedUrl("index.html"));

        for (String path : List.of("/index.html", "/history", "/stats", "/session/42")) {
            mockMvc.perform(get(path))
                    .andExpect(status().isOk())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
                    .andExpect(header().string("Cache-Control", containsString("no-store")))
                    .andExpect(header().doesNotExist("Last-Modified"))
                    .andExpect(content().string(containsString("SPA Test Shell")));
        }

        verifyNoInteractions(workoutDayService, userService);
    }

    @Test
    void spaHtmlRoutes_ignoreIfModifiedSinceAndNeverReturn304() throws Exception {
        for (String ifModifiedSince : List.of(
                "Fri, 01 Feb 1980 00:00:00 GMT",
                "Thu, 31 Dec 2026 04:42:58 GMT")) {
            for (String path : List.of("/index.html", "/history")) {
                mockMvc.perform(get(path).header("If-Modified-Since", ifModifiedSince))
                        .andExpect(status().isOk())
                        .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
                        .andExpect(header().string("Cache-Control", containsString("no-store")))
                        .andExpect(header().doesNotExist("Last-Modified"))
                        .andExpect(content().string(containsString("SPA Test Shell")));
            }
        }

        verifyNoInteractions(workoutDayService, userService);
    }

    @Test
    void existingStaticAssets_serveFileDirectlyWithExpectedCacheHeaders() throws Exception {
        mockMvc.perform(get("/assets/app.js"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", containsString("immutable")))
                .andExpect(header().doesNotExist("Last-Modified"))
                .andExpect(content().string(containsString("spa-test-asset")));

        mockMvc.perform(get("/icons/icon-192.png"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", containsString("max-age=604800")))
                .andExpect(header().doesNotExist("Last-Modified"))
                .andExpect(content().string(containsString("spa-test-icon")));

        mockMvc.perform(get("/manifest.webmanifest"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", containsString("no-store")))
                .andExpect(header().doesNotExist("Last-Modified"))
                .andExpect(content().string(containsString("Workout Tracker")));

        verifyNoInteractions(workoutDayService, userService);
    }

    @Test
    void apiRoutes_continueMatchingControllersAndReturnProblemDetail404WhenUnknown() throws Exception {
        when(userService.existsById(1L)).thenReturn(true);
        when(workoutDayService.getWorkoutDays(1L, false))
                .thenReturn(List.of(new WorkoutDay(1L, "Chest & Triceps", 1, true)));

        mockMvc.perform(get("/api/v1/workout-days")
                        .header(UserContextInterceptor.USER_ID_HEADER, "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Chest & Triceps"));

        for (String unknownApiPath : List.of("/api", "/api/", "/api/v1/does-not-exist")) {
            mockMvc.perform(get(unknownApiPath))
                    .andExpect(status().isNotFound())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.title").value("Not Found"))
                    .andExpect(jsonPath("$.status").value(404));
        }
    }

    @Test
    void swaggerDocsAndMissingFileAssets_doNotFallbackToIndexHtml() throws Exception {
        for (String excludedPath : List.of(
                "/swagger-ui/does-not-exist",
                "/v3/api-docs/does-not-exist",
                "/assets/missing.js",
                "/icons/missing.png",
                "/favicon.ico")) {
            mockMvc.perform(get(excludedPath))
                    .andExpect(status().isNotFound())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.title").value("Not Found"))
                    .andExpect(jsonPath("$.status").value(404));
        }

        verifyNoInteractions(workoutDayService, userService);
    }

    @Test
    void webManifestMimeTypeCustomizer_registersManifestJsonWhilePreservingDefaults() {
        ConfigurableServletWebServerFactory factory = mock(ConfigurableServletWebServerFactory.class);

        webManifestMimeTypeCustomizer.customize(factory);

        ArgumentCaptor<MimeMappings> captor = ArgumentCaptor.forClass(MimeMappings.class);
        verify(factory).setMimeMappings(captor.capture());

        MimeMappings mappings = captor.getValue();
        assertThat(mappings.get("webmanifest")).isEqualTo("application/manifest+json");
        assertThat(mappings.get("html")).isEqualTo("text/html");
    }
}
