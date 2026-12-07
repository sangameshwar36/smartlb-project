# Multi-stage production Dockerfile for SmartLB-AI Spring Boot Backend
# Stage 1: Build application using Maven and OpenJDK 21
FROM eclipse-temurin:21-jdk-jammy AS builder

WORKDIR /build

# Copy Maven wrapper and descriptor first to optimize Docker layer caching
COPY pom.xml mvnw ./
COPY .mvn .mvn/

# Pre-fetch dependencies
RUN chmod +x ./mvnw && ./mvnw dependency:go-offline -B || true

# Copy source code and build production artifact
COPY src ./src
RUN ./mvnw clean package -DskipTests -B

# Stage 2: Minimal runtime image
FROM eclipse-temurin:21-jre-jammy AS runtime

# Install curl for container health check with minimum footprint
RUN apt-get update && apt-get install -y --no-install-recommends \
    curl \
    && rm -rf /var/lib/apt/lists/*

# Create dedicated non-root user and group
RUN groupadd -g 10001 spring && \
    useradd -u 10001 -g spring -s /bin/sh -m spring

WORKDIR /app

# Copy executable jar from builder stage
COPY --from=builder --chown=spring:spring /build/target/*.jar app.jar

# Configure JVM container ergonomics and memory safety
ENV JAVA_OPTS="-XX:+UseContainerSupport -XX:MaxRAMPercentage=75.0 -XX:InitialRAMPercentage=25.0 -XX:+ExitOnOutOfMemoryError"
ENV SERVER_PORT=8080
ENV SPRING_PROFILES_ACTIVE=prod

USER spring:spring

EXPOSE 8080

HEALTHCHECK --interval=20s --timeout=5s --start-period=40s --retries=3 \
  CMD curl -f http://localhost:${SERVER_PORT}/actuator/health || exit 1

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]

