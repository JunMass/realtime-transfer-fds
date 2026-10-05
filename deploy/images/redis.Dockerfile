# Security candidate only. EC2 adoption requires scan and stage-end acceptance.
# redis:7.4.11-alpine, Linux amd64 manifest (not a mutable tag).
FROM redis@sha256:ca0acbb137c1dc3339c8b147a58fd6f42775d4599327b50e7b116c23de501af2

LABEL com.example.fds.purpose="stage14-security-candidate" \
      com.example.fds.security.openssl="3.3.7-r2" \
      com.example.fds.acceptance="pending"

# Keep libcrypto/libssl aligned. Retain the official Redis entrypoint.
RUN apk add --no-cache 'libcrypto3=3.3.7-r2' 'libssl3=3.3.7-r2'
