package com.dwallet.transaction.infrastructure.adapter.messaging;

import com.dwallet.common.event.outbox.Outbox;
import com.dwallet.transaction.application.domain.model.Currency;
import com.dwallet.transaction.application.domain.model.Transaction;
import com.dwallet.transaction.application.domain.model.TransactionType;
import com.dwallet.transaction.application.port.TransactionEventPort;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.UUID;

@Component
@AllArgsConstructor
public class TransactionEventPublisher implements TransactionEventPort {

    public static final String TOPIC = "transaction.events.v1";

    private final Outbox outbox;

    @Override
    public void completed(Transaction transaction) {
        add(transaction, "TransactionCompleted", new TransactionCompleted(
                transaction.getId(),
                transaction.getType(),
                transaction.getUserId(),
                transaction.getSenderName(),
                transaction.getSenderEmail(),
                transaction.getCounterpartyUserId(),
                transaction.getCounterpartyName(),
                transaction.getCounterpartyEmail(),
                transaction.getAmount(),
                transaction.getCurrency(),
                transaction.getCompletedAt()));
    }

    @Override
    public void failed(Transaction transaction) {
        add(transaction, "TransactionFailed", new TransactionFailed(
                transaction.getId(),
                transaction.getType(),
                transaction.getUserId(),
                transaction.getSenderEmail(),
                transaction.getCounterpartyName(),
                transaction.getAmount(),
                transaction.getCurrency(),
                transaction.getFailureCode()));
    }

    private void add(Transaction transaction, String eventType, Object payload) {
        outbox.add(TOPIC, "Transaction", transaction.getId(), eventType, payload);
    }

    private record TransactionCompleted(
            UUID transactionId,
            TransactionType type,
            UUID userId,
            String senderName,
            String userEmail,
            UUID counterpartyUserId,
            String counterpartyName,
            String counterpartyEmail,
            long amount,
            Currency currency,
            Instant completedAt) {
    }

    private record TransactionFailed(
            UUID transactionId,
            TransactionType type,
            UUID userId,
            String userEmail,
            String counterpartyName,
            long amount,
            Currency currency,
            String failureCode) {
    }

}
