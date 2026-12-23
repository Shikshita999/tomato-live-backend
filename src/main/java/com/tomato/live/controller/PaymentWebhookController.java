package com.tomato.live.controller;

import com.tomato.live.dto.PaymentWebhookDto.PaymentWebhookResponse;
import com.tomato.live.payment.PaymentWebhookService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/payments")
@Tag(name = "Payments", description = "HMAC-SHA256 verified payment webhook processing")
public class PaymentWebhookController {

    private final PaymentWebhookService paymentWebhookService;

    public PaymentWebhookController(PaymentWebhookService paymentWebhookService) {
        this.paymentWebhookService = paymentWebhookService;
    }

    @PostMapping("/webhook")
    @Operation(summary = "Handle payment webhook with HMAC-SHA256 X-Signature verification and replay protection")
    public ResponseEntity<PaymentWebhookResponse> handleWebhook(
            @RequestHeader(value = "X-Signature", required = false) String signature,
            @RequestBody String rawPayload) {
        return ResponseEntity.ok(paymentWebhookService.processWebhook(rawPayload, signature));
    }
}
