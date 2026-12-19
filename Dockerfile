# Base indexes verified against Docker Hub on 2026-10-03; refresh deliberately.
FROM eclipse-temurin:21-jdk-noble@sha256:70898f0f893a6b772a0f29834d8b022e3ac20b6a0c33a922973cf66342ef56be AS builder

WORKDIR /workspace
COPY --chmod=0755 gradlew ./gradlew
COPY gradle/wrapper/ ./gradle/wrapper/
COPY build.gradle settings.gradle gradle.properties ./
COPY src/main/ ./src/main/

# Tests remain a separate CI gate; no Docker socket or test containers here.
RUN ./gradlew bootJar --no-daemon

# Runtime index refreshed 2026-12-18 (JAVA_VERSION=jdk-21.0.13.1+2, amd64 config created
# 2026-12-16). This base already ships glibc 2.39-0ubuntu8.13, so the glibc pin is gone.
FROM eclipse-temurin:21-jre-noble@sha256:db4cf61361c5cea7f09b6bbfecfc909f5be488e00f8fb03a17c4426df1e05a25 AS runtime

# CVE-2026-150246 (High): this base ships shadow (login, passwd) 1:4.13+dfsg1-4ubuntu3.2.
# Ubuntu fixed it in 1:4.13+dfsg1-4ubuntu3.4, but no Temurin 21-jre-noble index includes it
# yet (the index above is the latest as of 2026-12-18).
# Upgrade only these two packages to a pinned version, not a full apt-get upgrade.
# Delete this RUN once the Temurin base image includes 1:4.13+dfsg1-4ubuntu3.4 or later.
# Kept above ARG VCS_REF so a new revision does not invalidate this layer's cache.
RUN apt-get update \
 && DEBIAN_FRONTEND=noninteractive apt-get install -y --no-install-recommends --only-upgrade \
      login=1:4.13+dfsg1-4ubuntu3.4 passwd=1:4.13+dfsg1-4ubuntu3.4 \
 && rm -rf /var/lib/apt/lists/*

ARG VCS_REF=local-dirty
LABEL org.opencontainers.image.title="realtime-transfer-fds" \
      org.opencontainers.image.revision="${VCS_REF}"

WORKDIR /app
# Keep this path aligned with settings.gradle, build.gradle version and APP_JAR in .github/workflows/ci.yml.
# CI replaces the builder stage with the tested JAR (docker build --build-context builder=...).
COPY --from=builder --chmod=0444 /workspace/build/libs/realtime-transfer-fds-0.0.1-SNAPSHOT.jar /app/app.jar

# Connection details and credentials must be provided at runtime.
ENV SPRING_PROFILES_ACTIVE=prod
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
