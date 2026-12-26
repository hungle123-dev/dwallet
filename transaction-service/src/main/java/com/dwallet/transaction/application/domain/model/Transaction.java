package com.dwallet.transaction.application.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;

@Getter
@Builder(toBuilder = true)
@AllArgsConstructor
public class Transaction {

    //hạn mức ngày tính theo giờ Việt Nam
    private static final ZoneId LIMIT_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final UUID id;

    private final TransactionType type;

    private TransactionStatus status;

    private final UUID userId;

    private final UUID counterpartyUserId;

    //tên đã che, ghi lại lúc tạo giao dịch
    private final String senderName;

    private final String counterpartyName;

    private final long amount;

    private final Currency currency;

    private final String description;

    private final String idempotencyKey;

    private final String requestHash;

    private String failureCode;

    private final Instant createdAt;

    private Instant completedAt;

    //ngày bị trừ hạn mức: trả lại cũng trả đúng ngày này, kể cả khi đã qua nửa đêm
    public LocalDate limitDate() {
        return createdAt.atZone(LIMIT_ZONE).toLocalDate();
    }

    //người nhận chỉ thấy giao dịch khi tiền đã tới ví
    public boolean isVisibleTo(UUID viewerId) {
        return userId.equals(viewerId)
                || counterpartyUserId.equals(viewerId) && status == TransactionStatus.COMPLETED;
    }

    public Direction directionFor(UUID viewerId) {
        return userId.equals(viewerId) ? Direction.OUT : Direction.IN;
    }

    public void complete(Instant now) {
        moveTo(TransactionStatus.COMPLETED);
        completedAt = now;
    }

    public void fail(String code) {
        moveTo(TransactionStatus.FAILED);
        failureCode = code;
    }

    private void moveTo(TransactionStatus next) {
        if (!status.canMoveTo(next)) {
            throw new IllegalStateException("Transaction " + id + " cannot move from " + status + " to " + next);
        }
        status = next;
    }

}
