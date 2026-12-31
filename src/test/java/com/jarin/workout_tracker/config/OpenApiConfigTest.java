package com.jarin.workout_tracker.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.Paths;
import io.swagger.v3.oas.models.parameters.Parameter;
import org.junit.jupiter.api.Test;
import org.springdoc.core.customizers.OpenApiCustomizer;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OpenApiConfigTest {

    private final OpenApiCustomizer customizer = new OpenApiConfig().userIdHeaderOpenApiCustomizer();

    @Test
    void customizer_addsRequiredUserIdHeaderOnlyToScopedApiV1Operations() {
        OpenAPI openApi = new OpenAPI().paths(new Paths()
                .addPathItem("/api/v1/health", new PathItem().get(new Operation()))
                .addPathItem("/api/v1/users", new PathItem().get(new Operation()).post(new Operation()))
                .addPathItem("/api/v1/users/{id}", new PathItem().patch(new Operation()))
                .addPathItem("/api/v1/workout-days", new PathItem().get(new Operation()).post(new Operation()))
                .addPathItem("/api/v1/rotation/next", new PathItem().get(new Operation()))
                .addPathItem("/api/v1/stats/weekly-volume", new PathItem().get(new Operation()))
        );

        customizer.customise(openApi);
        // Running a second time must not duplicate the header parameter.
        customizer.customise(openApi);

        assertNull(openApi.getPaths().get("/api/v1/health").getGet().getParameters());
        assertNull(openApi.getPaths().get("/api/v1/users").getGet().getParameters());
        assertNull(openApi.getPaths().get("/api/v1/users").getPost().getParameters());
        assertNull(openApi.getPaths().get("/api/v1/users/{id}").getPatch().getParameters());

        for (Operation op : List.of(
                openApi.getPaths().get("/api/v1/workout-days").getGet(),
                openApi.getPaths().get("/api/v1/workout-days").getPost(),
                openApi.getPaths().get("/api/v1/rotation/next").getGet(),
                openApi.getPaths().get("/api/v1/stats/weekly-volume").getGet()
        )) {
            assertEquals(1, op.getParameters().size());
            Parameter header = op.getParameters().getFirst();
            assertEquals("header", header.getIn());
            assertEquals(UserContextInterceptor.USER_ID_HEADER, header.getName());
            assertTrue(Boolean.TRUE.equals(header.getRequired()));
            assertEquals("integer", header.getSchema().getType());
            assertEquals("int64", header.getSchema().getFormat());
        }
    }
}
