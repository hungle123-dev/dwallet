package com.dwallet.user.infrastructure.adapter.persistence;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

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

    //hash của PIN 6 số dễ bị dò, không để lọt vào log
    @ToString.Exclude
    private String pinHash;

    private int failedAttempts;

    private Instant lockedUntil;

    private Instant updatedAt;

}
