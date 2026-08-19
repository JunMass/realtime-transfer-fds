package com.example.realtime.transfer.controller;

import com.example.realtime.transfer.dto.CreateTransferRequest;
import com.example.realtime.transfer.dto.TransferAcceptedResponse;
import com.example.realtime.transfer.service.TransferRequestService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/transfers")
public class TransferController {

    private final TransferRequestService transferRequestService;

    public TransferController(
            TransferRequestService transferRequestService
    ) {
        this.transferRequestService = transferRequestService;
    }

    @PostMapping
    public ResponseEntity<TransferAcceptedResponse> requestTransfer(
            @Valid @RequestBody CreateTransferRequest request
    ) {
        TransferAcceptedResponse response =
                transferRequestService.requestTransfer(request);

        return ResponseEntity.accepted().body(response);
    }
}