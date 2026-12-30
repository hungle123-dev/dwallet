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

    long fee;

    String description;

    Instant createdAt;

    List<LedgerEntry> entries;

    public boolean matches(Posting posting, List<PostingLine> lines) {
        return amount == posting.amount()
                && fee == posting.fee()
                && entries.size() == lines.size()
                && lines.stream().allMatch(this::hasEntry);
    }

    private boolean hasEntry(PostingLine line) {
        return entries.stream().anyMatch(entry -> entry.getDirection() == line.direction()
                && entry.getAccountId().equals(line.account().getId())
                && entry.getAmount() == line.amount());
    }

}
