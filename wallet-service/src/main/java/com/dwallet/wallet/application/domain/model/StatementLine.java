package com.dwallet.wallet.application.domain.model;

import lombok.Builder;
import lombok.Value;

import java.time.Instant;
import java.util.UUID;

@Value
@Builder
public class StatementLine {

    UUID entryId;

    long accountSeq;

    UUID referenceId;

    PostingType postingType;

    Direction direction;

    long amount;

    long balanceAfter;

    Currency currency;

    String description;

    Instant createdAt;

}
