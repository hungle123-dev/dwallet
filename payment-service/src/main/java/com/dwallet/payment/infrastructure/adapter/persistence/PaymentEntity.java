package com.dwallet.payment.infrastructure.adapter.persistence;

import com.dwallet.payment.application.domain.model.Currency;
import com.dwallet.payment.application.domain.model.PaymentStatus;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Entity
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "payments")
public class PaymentEntity {

    @Id
    private UUID id;

    private UUID transactionId;

    private String direction;

    private String provider;

    private String sessionId;

    private String providerRef;

    private String checkoutUrl;

    private long amount;

    @Enumerated(EnumType.STRING)
    private Currency currency;

    @Enumerated(EnumType.STRING)
    private PaymentStatus status;

    private String failureReason;

    private Instant providerCompletedAt;

    private Instant openedAt;

    private Instant nextCheckAt;

    private Instant createdAt;

    private Instant updatedAt;

}
