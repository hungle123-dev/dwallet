package com.dwallet.wallet.application.domain.model;

import lombok.Builder;
import lombok.Value;

import java.util.UUID;

@Value
@Builder
public class LedgerEntry {

    int lineNo;

    UUID accountId;

    long accountSeq;

    Direction direction;

    long amount;

    long balanceAfter;

}
