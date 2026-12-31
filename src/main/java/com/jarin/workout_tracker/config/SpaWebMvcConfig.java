package com.jarin.workout_tracker.config;

import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.server.MimeMappings;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.boot.web.server.servlet.ConfigurableServletWebServerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.PathResourceResolver;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

@Configuration
public class SpaWebMvcConfig implements WebMvcConfigurer {

    private final String[] staticLocations;

    public SpaWebMvcConfig(
            @Value("${spring.web.resources.static-locations:classpath:/static/}") String[] staticLocations) {
        this.staticLocations = staticLocations;
    }

    @Bean
    WebServerFactoryCustomizer<ConfigurableServletWebServerFactory> webManifestMimeTypeCustomizer() {
        return factory -> {
            MimeMappings mappings = new MimeMappings(MimeMappings.DEFAULT);
            mappings.add("webmanifest", "application/manifest+json");
            factory.setMimeMappings(mappings);
        };
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        // Spring Boot reproducible JARs stamp every entry with 1980-02-01.
        // Disable Last-Modified so stale browser caches never receive false 304 Not Modified responses after deploys.
        registry.addResourceHandler("/assets/**")
                .addResourceLocations(subLocations("assets/"))
                .setCacheControl(CacheControl.maxAge(365, TimeUnit.DAYS).cachePublic().immutable())
                .setUseLastModified(false);

        registry.addResourceHandler("/icons/**")
                .addResourceLocations(subLocations("icons/"))
                .setCacheControl(CacheControl.maxAge(7, TimeUnit.DAYS).cachePublic())
                .setUseLastModified(false);

        registry.addResourceHandler("/**")
                .addResourceLocations(staticLocations)
                .setCacheControl(CacheControl.noStore())
                .setUseLastModified(false)
                .resourceChain(false)
                .addResolver(new PathResourceResolver() {
                    @Override
                    protected Resource getResource(@NonNull String resourcePath, @NonNull Resource location) throws IOException {
                        if (resourcePath.isEmpty() || resourcePath.equals("/")) {
                            return resolveIndexHtml(location);
                        }
                        Resource requested = super.getResource(resourcePath, location);
                        if (requested != null) {
                            return requested;
                        }
                        if (isExcludedFromSpaFallback(resourcePath)) {
                            return null;
                        }
                        return resolveIndexHtml(location);
                    }
                });
    }

    private String[] subLocations(String subPath) {
        String[] result = new String[staticLocations.length];
        for (int i = 0; i < staticLocations.length; i++) {
            String base = staticLocations[i].endsWith("/") ? staticLocations[i] : staticLocations[i] + "/";
            result[i] = base + subPath;
        }
        return result;
    }

    private static Resource resolveIndexHtml(Resource location) throws IOException {
        Resource indexHtml = location.createRelative("index.html");
        return (indexHtml.exists() && indexHtml.isReadable()) ? indexHtml : null;
    }

    private static boolean isExcludedFromSpaFallback(String resourcePath) {
        String normalized = resourcePath.startsWith("/") ? resourcePath.substring(1) : resourcePath;
        if (normalized.equals("api") || normalized.startsWith("api/")
                || normalized.equals("swagger-ui") || normalized.startsWith("swagger-ui/")
                || normalized.equals("v3/api-docs") || normalized.startsWith("v3/api-docs/")) {
            return true;
        }
        int lastSlash = normalized.lastIndexOf('/');
        String lastSegment = lastSlash >= 0 ? normalized.substring(lastSlash + 1) : normalized;
        return lastSegment.contains(".");
    }
}
