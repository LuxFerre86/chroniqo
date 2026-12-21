FROM eclipse-temurin:25-jre-noble

ARG APP_VERSION=dev
ARG JAR_FILE=target/*.jar
ARG JVM_ARGS=""

# Image Metadata (OCI standard — the source label links the GHCR package to this repo)
LABEL org.opencontainers.image.authors="LuxFerre86" \
      org.opencontainers.image.title="chroniqo" \
      org.opencontainers.image.description="Self-hosted time tracking web application built with Spring Boot and React" \
      org.opencontainers.image.url="https://github.com/LuxFerre86/chroniqo" \
      org.opencontainers.image.source="https://github.com/LuxFerre86/chroniqo" \
      org.opencontainers.image.licenses="AGPL-3.0-or-later" \
      org.opencontainers.image.version="${APP_VERSION}"

# Environment variables
ENV APP_VERSION=${APP_VERSION} \
    JVM_ARGS=${JVM_ARGS} \
    JAVA_OPTS="-XX:+UseG1GC -XX:MaxRAMPercentage=85.0 -XX:MinRAMPercentage=50.0 -XX:+UnlockExperimentalVMOptions -XX:G1ReservePercent=5 -XX:InitiatingHeapOccupancyPercent=35"

# Install curl for healthcheck
RUN apt-get update && apt-get upgrade -y && apt-get install -y --no-install-recommends \
    curl \
    && rm -rf /var/lib/apt/lists/*

# Create non-root user
RUN groupadd -g 999 appuser \
 && useradd -r -u 999 -g appuser appuser \
 && mkdir -p /app/logs \
 && chown -R appuser:appuser /app

WORKDIR /app
COPY --chown=appuser:appuser ${JAR_FILE} /app/app.jar

USER appuser
EXPOSE 8080

HEALTHCHECK --interval=30s --timeout=10s --start-period=40s --retries=3 \
    CMD curl --fail --silent http://localhost:8080/actuator/health/readiness || exit 1

# Shell form so that JAVA_OPTS and JVM_ARGS env-variables are expanded at runtime
ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS $JVM_ARGS -jar /app/app.jar"]
