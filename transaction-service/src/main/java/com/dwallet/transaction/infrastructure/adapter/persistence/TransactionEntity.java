package com.dwallet.transaction.infrastructure.adapter.persistence;

import com.dwallet.transaction.application.domain.model.Currency;
import com.dwallet.transaction.application.domain.model.TransactionStatus;
import com.dwallet.transaction.application.domain.model.TransactionType;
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
@Table(name = "transactions")
public class TransactionEntity {

    @Id
    private UUID id;

    @Enumerated(EnumType.STRING)
    private TransactionType type;

    @Enumerated(EnumType.STRING)
    private TransactionStatus status;

    private UUID userId;

    private UUID counterpartyUserId;

    private String senderName;

    private String counterpartyName;

    private String senderEmail;

    private String counterpartyEmail;

    private long amount;

    @Enumerated(EnumType.STRING)
    private Currency currency;

    private String description;

    private String idempotencyKey;

    private String requestHash;

    private String failureCode;

    private Instant createdAt;

    private Instant updatedAt;

    private Instant completedAt;

}
