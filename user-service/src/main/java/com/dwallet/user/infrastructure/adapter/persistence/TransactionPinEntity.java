package com.dwallet.user.infrastructure.adapter.persistence;

import jakarta.persistence.Entity;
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
@Table(name = "transaction_pins")
public class TransactionPinEntity {

    @Id
    private UUID userId;

    private String pinHash;

    private int failedAttempts;

    private Instant lockedUntil;

    private Instant updatedAt;

}
