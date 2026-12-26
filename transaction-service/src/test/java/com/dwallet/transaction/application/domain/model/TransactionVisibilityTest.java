package com.dwallet.transaction.application.domain.model;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TransactionVisibilityTest {

    private final UUID sender = UUID.randomUUID();

    private final UUID recipient = UUID.randomUUID();

    @ParameterizedTest
    @EnumSource(TransactionStatus.class)
    void shouldShowSenderEveryStatusAndRecipientOnlyCompleted(TransactionStatus status) {
        var transaction = transaction(status);

        assertTrue(transaction.isVisibleTo(sender));
        assertEquals(status == TransactionStatus.COMPLETED, transaction.isVisibleTo(recipient));
        assertFalse(transaction.isVisibleTo(UUID.randomUUID()));
    }

    @Test
    void shouldPointMoneyOutForSenderAndInForRecipient() {
        var transaction = transaction(TransactionStatus.COMPLETED);

        assertEquals(Direction.OUT, transaction.directionFor(sender));
        assertEquals(Direction.IN, transaction.directionFor(recipient));
    }

    private Transaction transaction(TransactionStatus status) {
        return Transaction.builder().userId(sender).counterpartyUserId(recipient).status(status).build();
    }

}
