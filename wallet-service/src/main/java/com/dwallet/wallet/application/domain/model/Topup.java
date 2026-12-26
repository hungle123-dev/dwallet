package com.dwallet.wallet.application.domain.model;

import com.dwallet.wallet.application.exception.InvalidPostingException;

import java.util.UUID;

public record Topup(UUID referenceId, UUID ownerId, long amount, String description) implements Posting {

    public Topup {
        if (amount <= 0) {
            throw new InvalidPostingException("Amount must be greater than 0");
        }
    }

    @Override
    public PostingType type() {
        return PostingType.TOPUP_CREDIT;
    }

}
