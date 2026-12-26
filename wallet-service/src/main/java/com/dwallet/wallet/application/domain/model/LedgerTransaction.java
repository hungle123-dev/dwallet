package com.dwallet.wallet.application.domain.model;

import lombok.Builder;
import lombok.Value;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Value
@Builder
public class LedgerTransaction {

    UUID id;

    UUID referenceId;

    PostingType postingType;

    Currency currency;

    long amount;

    String description;

    Instant createdAt;

    List<LedgerEntry> entries;

    public boolean matches(long amount, UUID debitedAccountId, UUID creditedAccountId) {
        return this.amount == amount
                && hasEntry(Direction.DEBIT, debitedAccountId)
                && hasEntry(Direction.CREDIT, creditedAccountId);
    }

    private boolean hasEntry(Direction direction, UUID accountId) {
        return entries.stream()
                .anyMatch(entry -> entry.getDirection() == direction && entry.getAccountId().equals(accountId));
    }

}
