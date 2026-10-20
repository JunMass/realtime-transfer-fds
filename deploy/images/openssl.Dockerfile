# Local follow-up candidate only. Default to the reviewed local Nginx digest;
# supply the reviewed PostgreSQL zlib candidate for a PostgreSQL patch.
# The caller must check the base image ID before using a mutable local tag.
ARG SERVICE_BASE=realtime-transfer-fds/nginx:candidate-20261005-zlib@sha256:b05d1c65b730054edb8e4e5630d33ea14b99c32914338489484ad2e0d15fb669
FROM ${SERVICE_BASE}

USER root
LABEL com.example.fds.purpose="stage14-security-candidate" \
      com.example.fds.security.openssl="3.5.9-r0" \
      com.example.fds.acceptance="pending"

# Stay on the base image's signed stable Alpine repositories. Do not use edge,
# replace unrelated packages, or remove the existing zlib backport.
RUN apk info --exists fds-zlib \
    && apk add --no-cache 'libcrypto3=3.5.9-r0' 'libssl3=3.5.9-r0' \
    && apk info --exists fds-zlib \
    && apk info --who-owns /usr/lib/libz.so.1.3.2
