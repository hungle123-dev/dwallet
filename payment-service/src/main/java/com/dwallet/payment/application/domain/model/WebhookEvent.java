package com.dwallet.payment.application.domain.model;

/**
 * Webhook đã kiểm chữ ký.
 *
 * @param id         mã do cổng thanh toán đặt, gửi lại thì vẫn mã đó
 * @param rawPayload nguyên văn, giữ lại để tra soát
 */
public record WebhookEvent(String id, String sessionId, String rawPayload, PaymentResult result) {

}
