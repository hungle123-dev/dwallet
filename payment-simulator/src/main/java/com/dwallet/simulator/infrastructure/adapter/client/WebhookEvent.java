package com.dwallet.simulator.infrastructure.adapter.client;

import com.dwallet.simulator.application.domain.model.Payment;
import com.dwallet.simulator.application.domain.model.PaymentStatus;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.UUID;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record WebhookEvent(String eventId, String type, String sessionId, String providerRef,
                           long amount, String currency, Instant completedAt, String failureReason) {

    public static WebhookEvent of(Payment payment) {
        return new WebhookEvent(
                "evt_" + UUID.randomUUID(),
                payment.status() == PaymentStatus.SUCCEEDED ? "payment.succeeded" : "payment.failed",
                payment.id(), payment.providerRef(), payment.amount(), "VND",
                payment.completedAt(), payment.failureReason());
    }

}
