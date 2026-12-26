package com.dwallet.transaction.application.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import java.time.Instant;
import java.util.UUID;

@Getter
@Builder(toBuilder = true)
@AllArgsConstructor
public class Transaction {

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
