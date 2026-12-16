# Base indexes verified against Docker Hub on 2026-10-03; refresh deliberately.
FROM eclipse-temurin:21-jdk-noble@sha256:70898f0f893a6b772a0f29834d8b022e3ac20b6a0c33a922973cf66342ef56be AS builder

WORKDIR /workspace
COPY --chmod=0755 gradlew ./gradlew
COPY gradle/wrapper/ ./gradle/wrapper/
COPY build.gradle settings.gradle gradle.properties ./
COPY src/main/ ./src/main/

# Tests remain a separate CI gate; no Docker socket or test containers here.
RUN ./gradlew bootJar --no-daemon

# Runtime index refreshed 2026-11-30 (JAVA_VERSION=jdk-21.0.13.1+2, ubuntu:noble 2026-11-10 base).
FROM eclipse-temurin:21-jre-noble@sha256:54999a956a8bf8be9af0052790a6a832bf91a62fad3199fd194c3cc28057fc62 AS runtime

# CVE-2026-136270 (High): this base ships glibc 2.39-0ubuntu8.12. Ubuntu fixed it in 8.13,
# but no Temurin 21-jre-noble index includes it yet (latest checked 2026-12-16 is 2026-12-02).
# Upgrade only these three packages to a pinned version, not a full apt-get upgrade.
# Delete this RUN once the Temurin base image includes 2.39-0ubuntu8.13 or later.
# Kept above ARG VCS_REF so a new revision does not invalidate this layer's cache.
RUN apt-get update \
 && DEBIAN_FRONTEND=noninteractive apt-get install -y --no-install-recommends --only-upgrade \
      libc6=2.39-0ubuntu8.13 libc-bin=2.39-0ubuntu8.13 locales=2.39-0ubuntu8.13 \
 && rm -rf /var/lib/apt/lists/*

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
