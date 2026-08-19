package com.example.realtime.transfer.dto;

import java.util.UUID;

public record TransferAcceptedResponse(
        UUID requestId
) {
}