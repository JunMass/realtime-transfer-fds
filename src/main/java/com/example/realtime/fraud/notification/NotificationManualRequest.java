package com.example.realtime.fraud.notification;

public record NotificationManualRequest(long alertId, String operatorId, Reason reason) {
    public enum Reason { DESTINATION_REPAIRED, DELIVERY_REVIEWED }
    public NotificationManualRequest {
        if (alertId <= 0 || operatorId == null || !operatorId.matches("[A-Za-z0-9_.-]{1,80}") || reason == null) {
            throw new IllegalArgumentException("Invalid notification manual request");
        }
    }
}
