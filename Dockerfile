# Base indexes verified against Docker Hub on 2026-10-03; refresh deliberately.
FROM eclipse-temurin:21-jdk-noble@sha256:70898f0f893a6b772a0f29834d8b022e3ac20b6a0c33a922973cf66342ef56be AS builder

WORKDIR /workspace
COPY --chmod=0755 gradlew ./gradlew
COPY gradle/wrapper/ ./gradle/wrapper/
COPY build.gradle settings.gradle gradle.properties ./
COPY src/main/ ./src/main/

# Tests remain a separate CI gate; no Docker socket or test containers here.
RUN ./gradlew bootJar --no-daemon

FROM eclipse-temurin:21-jre-noble@sha256:22138efd69393501fccd8176ae16b01791ed71ff801b28f0359415389b17c766 AS runtime

ARG VCS_REF=local-dirty
LABEL org.opencontainers.image.title="realtime-transfer-fds" \
      org.opencontainers.image.revision="${VCS_REF}"

WORKDIR /app
# Keep this path aligned with settings.gradle and build.gradle version.
COPY --from=builder --chmod=0444 /workspace/build/libs/realtime-transfer-fds-0.0.1-SNAPSHOT.jar /app/app.jar

# Connection details and credentials must be provided at runtime.
ENV SPRING_PROFILES_ACTIVE=prod
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
