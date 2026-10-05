# Security candidate only. EC2 adoption requires scan and stage-end acceptance.
# nginx:1.30.5-alpine-slim, Linux amd64 manifest (not a mutable tag).
FROM nginx@sha256:1dcab0ce2a09f2f162804e5d06198736fd064d757e024d64f11d6bd57ee753f0

LABEL com.example.fds.purpose="stage14-security-candidate" \
      com.example.fds.security.pcre2="10.49-r0" \
      com.example.fds.acceptance="pending"

# Require the reviewed, signed Alpine revision; do not use edge packages.
RUN apk add --no-cache 'pcre2=10.49-r0'
