package com.dwallet.wallet.application.domain.model;

import com.dwallet.wallet.application.exception.InvalidPostingException;
import com.dwallet.wallet.application.exception.SelfTransferException;

import java.util.UUID;

public record Transfer(UUID referenceId, UUID senderId, UUID receiverId, long amount, String description)
        implements Posting {

    public Transfer {
        if (amount <= 0) {
            throw new InvalidPostingException("Amount must be greater than 0");
        }
        if (senderId.equals(receiverId)) {
            throw new SelfTransferException();
        }
    }

    @Override
    public PostingType type() {
        return PostingType.TRANSFER;
    }

}
