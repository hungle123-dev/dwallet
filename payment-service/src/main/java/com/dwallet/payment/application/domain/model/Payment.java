package com.dwallet.payment.application.domain.model;

import lombok.Builder;
import lombok.Getter;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * Một lần thu tiền qua cổng thanh toán. Mỗi giao dịch nạp có đúng một lần thu.
 */
@Getter
@Builder
public class Payment {

    //cổng tự gửi lại webhook trong khoảng 8 phút, nên đa số không cần hỏi
    private static final Duration FIRST_CHECK_AFTER = Duration.ofMinutes(5);

    private static final Duration RETRY_CHECK_AFTER = Duration.ofMinutes(5);

    //phiên không ai trả tiền thì cổng báo "đang chờ" mãi
    private static final Duration CHECK_FOR = Duration.ofHours(24);

    private final UUID id;

    private final UUID transactionId;

    private final long amount;

    private final Currency currency;

    private final Instant createdAt;

    private PaymentStatus status;

    //trống khi chưa mở được phiên
    private CheckoutSession session;

    //lúc mở được phiên, có thể trễ hơn lúc tạo nếu cổng không trả lời
    private Instant openedAt;

    private String failureReason;

    private Instant providerCompletedAt;

    //trống là không hỏi cổng thanh toán nữa
    private Instant nextCheckAt;

    public boolean isFor(long amount, Currency currency) {
        return this.amount == amount && this.currency == currency;
    }

    public void open(CheckoutSession session, Instant now) {
        moveTo(PaymentStatus.PENDING);
        this.session = session;
        this.openedAt = now;
        this.nextCheckAt = now.plus(FIRST_CHECK_AFTER);
    }

    public void finish(PaymentResult result) {
        moveTo(result.succeeded() ? PaymentStatus.SUCCEEDED : PaymentStatus.FAILED);
        this.failureReason = result.failureReason();
        this.providerCompletedAt = result.completedAt();
        this.nextCheckAt = null;
    }

    //càng lâu càng hỏi thưa: sau 5, 10, 20, 40 phút... và lần cuối sau 24 giờ
    public void planNextCheck(Instant now) {
        var lastCheckAt = openedAt.plus(CHECK_FOR);
        if (!now.isBefore(lastCheckAt)) {
            this.nextCheckAt = null;
            return;
        }
        var next = now.plus(Duration.between(openedAt, now));
        this.nextCheckAt = next.isBefore(lastCheckAt) ? next : lastCheckAt;
    }

    //cổng không trả lời thì chưa tính là đã hỏi
    public void retryCheck(Instant now) {
        this.nextCheckAt = now.plus(RETRY_CHECK_AFTER);
    }

    private void moveTo(PaymentStatus next) {
        if (!status.canMoveTo(next)) {
            throw new IllegalStateException("Payment %s cannot move from %s to %s".formatted(id, status, next));
        }
        this.status = next;
    }

}
