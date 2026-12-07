package com.smartlb.smartlb_ai.controller;

import com.smartlb.smartlb_ai.service.billing.payment.PaymentGatewayProvider;
import com.smartlb.smartlb_ai.service.billing.payment.PaymentGatewayService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/webhooks/payment")
@RequiredArgsConstructor
@Slf4j
public class PaymentWebhookController {

    private final PaymentGatewayService paymentGatewayService;

    @PostMapping("/{provider}")
    public ResponseEntity<Map<String, Object>> handleWebhook(
        @PathVariable String provider,
        @RequestBody String payload,
        @RequestHeader(value = "Stripe-Signature", required = false) String stripeSignature,
        @RequestHeader(value = "X-Razorpay-Signature", required = false) String razorpaySignature
    ) {
        String signature = stripeSignature != null ? stripeSignature : razorpaySignature;
        log.info("Received payment webhook for provider: {}", provider);

        PaymentGatewayProvider.WebhookResult result = paymentGatewayService.processWebhook(provider, payload, signature);

        return ResponseEntity.ok(Map.of(
            "received", true,
            "handled", result.handled(),
            "eventType", result.eventType() != null ? result.eventType() : "unknown",
            "status", result.status() != null ? result.status().name() : "ACK"
        ));
    }
}

