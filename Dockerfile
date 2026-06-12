# Multi-stage image for OCR Web API.
# Compatible with Docker and Podman on Linux hosts such as Fedora.
#
# Build stage: compiles Spring Boot application with Maven.
FROM docker.io/library/maven:3.9.9-eclipse-temurin-17 AS build

WORKDIR /workspace

# Copy pom first to allow dependency caching between builds.
COPY pom.xml ./
RUN mvn -B -DskipTests dependency:go-offline

COPY src ./src
RUN mvn -B -DskipTests package

# Runtime stage: Debian/Ubuntu-based JRE is safer for OpenCV native libraries than Alpine/musl.
FROM docker.io/library/eclipse-temurin:17-jre-jammy

# Native libraries commonly required by OpenCV Java/runtime image processing.
RUN apt-get update \
    && apt-get install -y --no-install-recommends \
        ca-certificates \
        curl \
        fontconfig \
        libgomp1 \
        libglib2.0-0 \
        libgl1 \
        libsm6 \
        libxext6 \
        libxrender1 \
    && rm -rf /var/lib/apt/lists/*

WORKDIR /app

RUN useradd --system --uid 10001 --home-dir /app --shell /usr/sbin/nologin appuser \
    && mkdir -p /app/models /app/ocr-output \
    && chown -R appuser:appuser /app

COPY --from=build /workspace/target/*.jar /app/app.jar

USER appuser

ENV JAVA_OPTS="-Xms256m -Xmx2g" \
    SERVER_PORT="8080" \
    OCR_MODELS_DIR="/app/models" \
    OCR_OUTPUT_DIR="/app/ocr-output"

EXPOSE 8080

HEALTHCHECK --interval=30s --timeout=5s --start-period=60s --retries=3 \
    CMD curl -fsS http://localhost:8080/actuator/health >/dev/null || exit 1

ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar /app/app.jar"]
