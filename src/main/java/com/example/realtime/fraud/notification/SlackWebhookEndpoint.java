package com.example.realtime.fraud.notification;

import java.net.URI;

/** Never bind as a record or include the URL in errors/toString. */
public final class SlackWebhookEndpoint {
    private final URI uri;
    private SlackWebhookEndpoint(URI uri) { this.uri = uri; }

    public static SlackWebhookEndpoint parse(String raw) {
        try {
            if (raw == null || raw.length() > 2048) throw new IllegalArgumentException();
            URI uri = URI.create(raw);
            if (!"https".equals(uri.getScheme()) || !"hooks.slack.com".equals(uri.getHost())
                    || uri.getPort() != -1 || uri.getRawUserInfo() != null
                    || uri.getRawQuery() != null || uri.getRawFragment() != null
                    || !uri.getRawPath().matches("/services/[A-Za-z0-9]+/[A-Za-z0-9]+/[A-Za-z0-9]+")) {
                throw new IllegalArgumentException();
            }
            return new SlackWebhookEndpoint(uri);
        } catch (RuntimeException invalid) {
            // Intentionally omit the cause: URI parsing errors can contain the secret input.
            throw new IllegalArgumentException("Invalid Slack webhook configuration");
        }
    }
    URI uri() { return uri; }
    @Override public String toString() { return "SlackWebhookEndpoint[REDACTED]"; }
}
