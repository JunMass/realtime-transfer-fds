package com.example.realtime.common.web;

public record FieldErrorResponse(
        String field,
        String message
) {
}
