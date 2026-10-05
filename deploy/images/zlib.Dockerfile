# Build with a reviewed repository@amd64 digest supplied by SERVICE_BASE.
ARG SERVICE_BASE=nginx@sha256:1dcab0ce2a09f2f162804e5d06198736fd064d757e024d64f11d6bd57ee753f0
FROM ${SERVICE_BASE} AS zlib-builder
USER root
RUN apk add --no-cache abuild build-base curl patch
WORKDIR /work/fds-zlib
COPY zlib/ ./
# abuild verifies every source/patch checksum and executes upstream and local
# checks. The temporary private signing key stays in the builder stage only.
RUN abuild-keygen -a -n \
    && cp /root/.abuild/*.rsa.pub /etc/apk/keys/ \
    && REPODEST=/out/packages abuild -F -r \
    && mkdir -p /out/keys \
    && cp /root/.abuild/*.rsa.pub /out/keys/

FROM ${SERVICE_BASE} AS candidate
USER root
ARG EXTRA_PACKAGES
LABEL com.example.fds.purpose="stage14-security-candidate" \
      com.example.fds.security.zlib="1.3.2+local-gzip-backport-d81c2d7" \
      com.example.fds.acceptance="pending"
COPY --from=zlib-builder /out/keys/ /etc/apk/keys/
COPY --from=zlib-builder /out/packages/work/x86_64/fds-zlib-1.3.2-r0.apk /tmp/fds-zlib.apk
# EXTRA_PACKAGES is an internal build parameter: pass only reviewed exact pins.
# Keep signature checks enabled. fds-zlib provides zlib and owns the shared lib.
RUN apk add --no-cache /tmp/fds-zlib.apk ${EXTRA_PACKAGES} \
    && apk del zlib \
    && apk info --who-owns /usr/lib/libz.so.1.3.2 \
    && rm /tmp/fds-zlib.apk
