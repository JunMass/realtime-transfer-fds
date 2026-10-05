# Security candidate only; not yet accepted for EC2 or existing KRaft data.
# Preserve the official 4.2.2 distribution, scripts, LICENSE and NOTICE.
FROM apache/kafka@sha256:daa39dc85acd37b148fad74d6b22b60fa5f7fa05048a5c8aa3b654140c63dd58 AS distribution

# Resolve aligned families and their transitive dependencies, not isolated JARs.
# gradle-wrapper is a named build context restricted to gradle/wrapper/.
FROM eclipse-temurin:21-jdk-noble@sha256:70898f0f893a6b772a0f29834d8b022e3ac20b6a0c33a922973cf66342ef56be AS libraries
COPY --from=distribution /opt/kafka/ /original/
COPY --from=gradle-wrapper / /workspace/gradle/wrapper/
COPY kafka4-dependencies.gradle /workspace/build.gradle
COPY kafka4-dependencies.lockfile /workspace/gradle.lockfile
COPY kafka4-verification-metadata.xml /workspace/gradle/verification-metadata.xml
COPY kafka4-smoke.java /workspace/kafka4-smoke.java
WORKDIR /workspace
RUN --mount=type=cache,id=fds-kafka-candidate-gradle,target=/root/.gradle \
    java -classpath gradle/wrapper/gradle-wrapper.jar org.gradle.wrapper.GradleWrapperMain \
        --no-daemon --max-workers=2 --console=plain --dependency-verification strict assembleCandidate \
    && javac -proc:none -classpath '/out/kafka/libs/*' -d /tmp/smoke kafka4-smoke.java \
    && java -classpath '/tmp/smoke:/out/kafka/libs/*' Kafka4DependencySmoke \
    && cp gradle.lockfile /out/kafka/DEPENDENCY_LOCK.txt \
    && cp gradle/verification-metadata.xml /out/kafka/DEPENDENCY_VERIFICATION.xml

# Same reviewed Temurin 21 Noble runtime family as the application image.
FROM eclipse-temurin:21-jre-noble@sha256:22138efd69393501fccd8176ae16b01791ed71ff801b28f0359415389b17c766 AS candidate
USER root
COPY --from=libraries --chown=1000:1000 /out/kafka/ /opt/kafka/
COPY --from=distribution --chown=1000:1000 /etc/kafka/ /etc/kafka/

# CDS archives depend on the exact JRE/platform. Do not reuse Alpine archives
# with this Ubuntu JRE. Keep the official wrapper/configuration flow intact.
RUN rm /opt/kafka/storage.jsa /opt/kafka/kafka.jsa \
    && sed -i \
        -e 's@ -XX:SharedArchiveFile=/opt/kafka/storage.jsa@@g' \
        -e 's@ -XX:SharedArchiveFile=/opt/kafka/kafka.jsa@@g' \
        /etc/kafka/docker/launch \
    && ! grep -q 'SharedArchiveFile=' /etc/kafka/docker/launch \
    && bash -n /etc/kafka/docker/run /etc/kafka/docker/launch /etc/kafka/docker/configure \
    && mkdir -p /mnt/shared/config /var/lib/kafka/data /var/lib/kafka/logs /etc/kafka/secrets \
    && chown 1000:1000 /mnt/shared/config /var/lib/kafka/data /var/lib/kafka/logs /etc/kafka/secrets

LABEL com.example.fds.purpose="stage14-security-candidate" \
      com.example.fds.security.scope="kafka4-os-jre-aligned-java" \
      com.example.fds.acceptance="pending"
ENV HOME=/opt/kafka \
    PATH=/opt/kafka/bin:$PATH
WORKDIR /opt/kafka
USER 1000:1000
# Offline, short distribution/JRE sanity check; no broker or storage format.
RUN java -version && /opt/kafka/bin/kafka-topics.sh --version
EXPOSE 9092
ENTRYPOINT ["/etc/kafka/docker/run"]
