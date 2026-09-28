package com.example.realtime.fraud.service;

public record FdsManualRequest(long transferId, String operatorId, Reason reason) {
    public enum Reason { REDIS_RESTORED, DATABASE_RESTORED }
    public FdsManualRequest {
        if (transferId <= 0 || operatorId == null || !operatorId.matches("[A-Za-z0-9_.-]{1,80}") || reason == null) {
            throw new IllegalArgumentException("Invalid manual recovery request");
        }
    }
}
