# syntax=docker/dockerfile:1

# Stage 1: Build the mobile-first React/TypeScript frontend bundle (ADR-08)
FROM node:22-alpine AS frontend-build
WORKDIR /frontend

COPY frontend/package.json frontend/package-lock.json ./
RUN --mount=type=cache,target=/root/.npm \
    npm ci

COPY frontend/ ./
RUN npm run build

# Stage 2: Build the Spring Boot executable JAR using JDK 25 and the Maven wrapper
FROM eclipse-temurin:25-jdk AS backend-build
WORKDIR /app

# Copy Maven wrapper and POM first to cache dependencies in a separate Docker layer
COPY mvnw pom.xml ./
COPY .mvn .mvn
RUN --mount=type=cache,target=/root/.m2 \
    sed -i 's/\r$//' mvnw && chmod +x mvnw && ./mvnw -B dependency:go-offline

# Copy backend source and embed the built frontend into Spring Boot static resources
COPY src src
COPY --from=frontend-build /frontend/dist/ src/main/resources/static/
RUN --mount=type=cache,target=/root/.m2 \
    ./mvnw -B package -DskipTests

# Stage 3: Minimal non-root JRE 25 runtime image
FROM eclipse-temurin:25-jre-alpine AS runtime
WORKDIR /app

# Create dedicated non-root system user and group
RUN addgroup -S appgroup && adduser -S -G appgroup appuser

COPY --from=backend-build --chown=appuser:appgroup /app/target/*.jar /app/app.jar

USER appuser
EXPOSE 8080

HEALTHCHECK --interval=30s --timeout=5s --start-period=30s --retries=3 \
    CMD wget -qO /dev/null http://localhost:8080/api/v1/health || exit 1

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
