# syntax=docker/dockerfile:1

# Stage 1: Build the Spring Boot executable JAR using JDK 25 and the Maven wrapper
FROM eclipse-temurin:25-jdk AS build
WORKDIR /app

# Copy Maven wrapper and POM first to cache dependencies in a separate Docker layer
COPY mvnw pom.xml ./
COPY .mvn .mvn
RUN --mount=type=cache,target=/root/.m2 \
    sed -i 's/\r$//' mvnw && chmod +x mvnw && ./mvnw -B dependency:go-offline

# Copy application source and package the fat JAR (unit tests run as a separate CI/pre-build gate)
COPY src src
RUN --mount=type=cache,target=/root/.m2 \
    ./mvnw -B package -DskipTests

# Stage 2: Minimal non-root JRE 25 runtime image
FROM eclipse-temurin:25-jre-alpine AS runtime
WORKDIR /app

# Create dedicated non-root system user and group
RUN addgroup -S appgroup && adduser -S -G appgroup appuser

COPY --from=build --chown=appuser:appgroup /app/target/*.jar /app/app.jar

USER appuser
EXPOSE 8080

HEALTHCHECK --interval=30s --timeout=5s --start-period=30s --retries=3 \
    CMD wget -qO /dev/null http://localhost:8080/api/v1/health || exit 1

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
