package com.dwallet.transaction.infrastructure.adapter.persistence;

import com.dwallet.transaction.application.domain.model.StatusChange;
import com.dwallet.transaction.application.domain.model.Transaction;
import com.dwallet.transaction.application.domain.model.TransactionQuery;
import com.dwallet.transaction.application.domain.model.TransactionStatus;
import com.dwallet.transaction.application.port.TransactionRepositoryPort;
import lombok.AllArgsConstructor;
import org.hibernate.id.uuid.UuidVersion7Strategy;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Component;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Component
@AllArgsConstructor
public class TransactionRepositoryAdapter implements TransactionRepositoryPort {

    private final TransactionRepository repository;

    private final TransactionStatusHistoryRepository historyRepository;

    private final Clock clock;

    @Override
    public Optional<Transaction> findByIdempotencyKey(UUID userId, String idempotencyKey) {
        return repository.findByUserIdAndIdempotencyKey(userId, idempotencyKey).map(this::toDomainObject);
    }

    @Override
    public Optional<Transaction> create(Transaction transaction) {
        var entity = toEntity(transaction);
        entity.setId(UuidVersion7Strategy.INSTANCE.generateUuid(null));
        if (repository.insertIfAbsent(entity) == 0) {
            return Optional.empty();
        }
        addHistory(entity.getId(), null, entity.getStatus(), null);
        return Optional.of(toDomainObject(entity));
    }

    @Override
    public Optional<Transaction> lock(UUID id) {
        return repository.lock(id).map(this::toDomainObject);
    }

    @Override
    public Optional<Transaction> read(UUID id) {
        return repository.findById(id).map(this::toDomainObject);
    }

    @Override
    public List<StatusChange> readHistory(UUID transactionId) {
        return historyRepository.findByTransactionIdOrderByCreatedAtAscIdAsc(transactionId)
                .stream()
                .map(entry -> new StatusChange(entry.getToStatus(), entry.getReason(), entry.getCreatedAt()))
                .toList();
    }

    @Override
    public List<Transaction> findVisibleTo(UUID userId, TransactionQuery query) {
        return repository.findVisibleTo(userId, query.types(), query.statuses(), query.from(), query.to(),
                        query.before().createdAt(), query.before().id(), Limit.of(query.limit()))
                .stream()
                .map(this::toDomainObject)
                .toList();
    }

    @Override
    public List<Transaction> findProcessingBefore(Instant updatedBefore, int limit) {
        return repository.findByStatusAndUpdatedAtBeforeOrderByUpdatedAt(
                        TransactionStatus.PROCESSING, updatedBefore, Limit.of(limit))
                .stream()
                .map(this::toDomainObject)
                .toList();
    }

    @Override
    public void removeIdempotencyKeysBefore(Instant createdBefore) {
        repository.removeIdempotencyKeys(createdBefore);
    }

    @Override
    public void touch(UUID id) {
        repository.touch(id, clock.instant());
    }

    @Override
    public void update(Transaction transaction) {
        var entity = repository.findById(transaction.getId()).orElseThrow();
        addHistory(entity.getId(), entity.getStatus(), transaction.getStatus(), transaction.getFailureCode());
        entity.setStatus(transaction.getStatus());
        entity.setFailureCode(transaction.getFailureCode());
        entity.setCompletedAt(transaction.getCompletedAt());
        entity.setUpdatedAt(clock.instant());
        repository.save(entity);
    }

    private void addHistory(UUID transactionId, TransactionStatus from, TransactionStatus to, String reason) {
        historyRepository.save(TransactionStatusHistoryEntity.builder()
                .transactionId(transactionId)
                .fromStatus(from)
                .toStatus(to)
                .reason(reason)
                .createdAt(clock.instant())
                .build());
    }

    private Transaction toDomainObject(TransactionEntity entity) {
        return Transaction.builder()
                .id(entity.getId())
                .type(entity.getType())
                .status(entity.getStatus())
                .userId(entity.getUserId())
                .counterpartyUserId(entity.getCounterpartyUserId())
                .senderName(entity.getSenderName())
                .counterpartyName(entity.getCounterpartyName())
                .senderEmail(entity.getSenderEmail())
                .counterpartyEmail(entity.getCounterpartyEmail())
                .amount(entity.getAmount())
                .currency(entity.getCurrency())
                .description(entity.getDescription())
                .idempotencyKey(entity.getIdempotencyKey())
                .requestHash(entity.getRequestHash())
                .failureCode(entity.getFailureCode())
                .createdAt(entity.getCreatedAt())
                .completedAt(entity.getCompletedAt())
                .build();
    }

    private TransactionEntity toEntity(Transaction transaction) {
        return TransactionEntity.builder()
                .type(transaction.getType())
                .status(transaction.getStatus())
                .userId(transaction.getUserId())
                .counterpartyUserId(transaction.getCounterpartyUserId())
                .senderName(transaction.getSenderName())
                .counterpartyName(transaction.getCounterpartyName())
                .senderEmail(transaction.getSenderEmail())
                .counterpartyEmail(transaction.getCounterpartyEmail())
                .amount(transaction.getAmount())
                .currency(transaction.getCurrency())
                .description(transaction.getDescription())
                .idempotencyKey(transaction.getIdempotencyKey())
                .requestHash(transaction.getRequestHash())
                .createdAt(transaction.getCreatedAt())
                .updatedAt(transaction.getCreatedAt())
                .build();
    }

}
