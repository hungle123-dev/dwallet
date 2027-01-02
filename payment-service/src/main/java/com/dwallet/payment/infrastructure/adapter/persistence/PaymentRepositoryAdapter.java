package com.dwallet.payment.infrastructure.adapter.persistence;

import com.dwallet.payment.application.domain.model.CheckoutSession;
import com.dwallet.payment.application.domain.model.Payment;
import com.dwallet.payment.application.port.PaymentRepositoryPort;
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
public class PaymentRepositoryAdapter implements PaymentRepositoryPort {

    static final String PROVIDER = "SIMULATOR";

    private static final String PAYIN = "PAYIN";

    private final PaymentRepository repository;

    private final Clock clock;

    @Override
    public Payment createIfAbsent(Payment payment) {
        repository.insertIfAbsent(PaymentEntity.builder()
                .id(UuidVersion7Strategy.INSTANCE.generateUuid(null))
                .transactionId(payment.getTransactionId())
                .direction(PAYIN)
                .provider(PROVIDER)
                .amount(payment.getAmount())
                .currency(payment.getCurrency())
                .status(payment.getStatus())
                .createdAt(payment.getCreatedAt())
                .updatedAt(payment.getCreatedAt())
                .build());
        return repository.findByTransactionId(payment.getTransactionId()).map(this::toDomainObject).orElseThrow();
    }

    @Override
    public Optional<Payment> lock(UUID id) {
        return repository.lock(id).map(this::toDomainObject);
    }

    @Override
    public Optional<Payment> lockBySessionId(String sessionId) {
        return repository.lockBySessionId(PROVIDER, sessionId).map(this::toDomainObject);
    }

    @Override
    public void update(Payment payment) {
        var entity = repository.findById(payment.getId()).orElseThrow();
        var session = payment.getSession();
        entity.setSessionId(session.id());
        entity.setProviderRef(session.providerRef());
        entity.setCheckoutUrl(session.checkoutUrl());
        entity.setStatus(payment.getStatus());
        entity.setFailureReason(payment.getFailureReason());
        entity.setProviderCompletedAt(payment.getProviderCompletedAt());
        entity.setOpenedAt(payment.getOpenedAt());
        entity.setNextCheckAt(payment.getNextCheckAt());
        entity.setUpdatedAt(clock.instant());
        repository.save(entity);
    }

    @Override
    public List<Payment> findToCheck(Instant now, int limit) {
        return repository.findByNextCheckAtLessThanEqualOrderByNextCheckAt(now, Limit.of(limit))
                .stream()
                .map(this::toDomainObject)
                .toList();
    }

    private Payment toDomainObject(PaymentEntity entity) {
        return Payment.builder()
                .id(entity.getId())
                .transactionId(entity.getTransactionId())
                .amount(entity.getAmount())
                .currency(entity.getCurrency())
                .status(entity.getStatus())
                .session(entity.getSessionId() == null ? null : new CheckoutSession(
                        entity.getSessionId(), entity.getProviderRef(), entity.getCheckoutUrl()))
                .failureReason(entity.getFailureReason())
                .providerCompletedAt(entity.getProviderCompletedAt())
                .openedAt(entity.getOpenedAt())
                .nextCheckAt(entity.getNextCheckAt())
                .createdAt(entity.getCreatedAt())
                .build();
    }

}
