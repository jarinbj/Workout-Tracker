package com.jarin.workout_tracker.config;

import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.parameters.Parameter;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;
import java.util.Map;

@Configuration
public class OpenApiConfig {

    @Bean
    OpenApiCustomizer userIdHeaderOpenApiCustomizer() {
        return openApi -> {
            if (openApi.getPaths() == null) {
                return;
            }
            for (Map.Entry<String, PathItem> entry : openApi.getPaths().entrySet()) {
                String path = entry.getKey();
                if (!requiresUserHeader(path)) {
                    continue;
                }
                for (Operation operation : entry.getValue().readOperations()) {
                    if (hasUserIdHeader(operation.getParameters())) {
                        continue;
                    }
                    operation.addParametersItem(
                            new Parameter()
                                    .in("header")
                                    .name(UserContextInterceptor.USER_ID_HEADER)
                                    .required(true)
                                    .description("Active user ID (from GET /api/v1/users)")
                                    .schema(new IntegerSchema().format("int64"))
                    );
                }
            }
        };
    }

    static boolean requiresUserHeader(String path) {
        if (path == null || !path.startsWith("/api/v1/")) {
            return false;
        }
        return !path.equals("/api/v1/health")
                && !path.equals("/api/v1/users")
                && !path.startsWith("/api/v1/users/");
    }

    private static boolean hasUserIdHeader(List<Parameter> parameters) {
        if (parameters == null) {
            return false;
        }
        return parameters.stream().anyMatch(param ->
                "header".equalsIgnoreCase(param.getIn())
                        && UserContextInterceptor.USER_ID_HEADER.equalsIgnoreCase(param.getName())
        );
    }
}
