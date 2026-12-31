package com.dwallet.simulator.infrastructure.adapter.persistence;

import com.dwallet.simulator.application.domain.model.Payment;
import com.dwallet.simulator.application.port.PaymentRepositoryPort;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

//khởi động lại là mất hết, đủ cho việc thử
@Component
public class InMemoryPaymentRepository implements PaymentRepositoryPort {

    private final Map<String, Payment> paymentsByReference = new ConcurrentHashMap<>();

    @Override
    public Payment createIfAbsent(Payment payment) {
        var existing = paymentsByReference.putIfAbsent(payment.reference(), payment);
        return existing == null ? payment : existing;
    }

    @Override
    public boolean replace(Payment current, Payment next) {
        return paymentsByReference.replace(current.reference(), current, next);
    }

    @Override
    public Optional<Payment> findById(String id) {
        return paymentsByReference.values().stream().filter(payment -> payment.id().equals(id)).findFirst();
    }

    @Override
    public Optional<Payment> findByReference(String reference) {
        return Optional.ofNullable(paymentsByReference.get(reference));
    }

    @Override
    public List<Payment> findCompletedBetween(Instant from, Instant to) {
        return paymentsByReference.values().stream()
                .filter(payment -> !payment.isPending())
                .filter(payment -> !payment.completedAt().isBefore(from) && payment.completedAt().isBefore(to))
                .sorted(Comparator.comparing(Payment::completedAt).thenComparing(Payment::providerRef))
                .toList();
    }

}
