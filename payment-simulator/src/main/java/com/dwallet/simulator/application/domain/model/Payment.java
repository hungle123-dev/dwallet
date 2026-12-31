package com.dwallet.simulator.application.domain.model;

import lombok.Builder;

import java.time.Instant;

/**
 * Một lần thu hoặc chi. Không đổi được; mỗi lần đổi trạng thái tạo một bản mới.
 *
 * @param reference mã do bên gọi đặt: gửi lại cùng mã thì không thu hay chi lần hai
 */
@Builder(toBuilder = true)
public record Payment(String id, String reference, String providerRef, Direction direction, long amount,
                      PaymentStatus status, String failureReason, Instant createdAt, Instant completedAt) {

    public boolean isPending() {
        return status == PaymentStatus.PENDING;
    }

    public Payment succeed(Instant now) {
        return toBuilder().status(PaymentStatus.SUCCEEDED).completedAt(now).build();
    }

    public Payment fail(String reason, Instant now) {
        return toBuilder().status(PaymentStatus.FAILED).failureReason(reason).completedAt(now).build();
    }

}
