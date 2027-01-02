package com.dwallet.payment.infrastructure.adapter.web;

import com.dwallet.payment.application.domain.model.Currency;

import java.time.Instant;

//nội dung webhook đúng như cổng thanh toán giả lập gửi
record SimulatorWebhook(String eventId, String type, String sessionId, Long amount, Currency currency,
                        Instant completedAt, String failureReason) {

    boolean isComplete() {
        return eventId != null && type != null && sessionId != null && amount != null && currency != null
                && completedAt != null;
    }

}
