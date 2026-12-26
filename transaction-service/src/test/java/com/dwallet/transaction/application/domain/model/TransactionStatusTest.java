package com.dwallet.transaction.application.domain.model;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TransactionStatusTest {

    @ParameterizedTest
    @CsvSource({
            "PROCESSING, PROCESSING, false",
            "PROCESSING, COMPLETED, true",
            "PROCESSING, FAILED, true",
            "COMPLETED, PROCESSING, false",
            "COMPLETED, COMPLETED, false",
            "COMPLETED, FAILED, false",
            "FAILED, PROCESSING, false",
            "FAILED, COMPLETED, false",
            "FAILED, FAILED, false"
    })
    void shouldOnlyAllowListedMoves(TransactionStatus from, TransactionStatus to, boolean allowed) {
        assertEquals(allowed, from.canMoveTo(to));
    }

    @ParameterizedTest
    @CsvSource({"COMPLETED", "FAILED"})
    void shouldNotChangeFinishedTransaction(TransactionStatus status) {
        var transaction = Transaction.builder().status(status).build();

        assertThrows(IllegalStateException.class, () -> transaction.complete(Instant.EPOCH));
        assertThrows(IllegalStateException.class, () -> transaction.fail("CODE"));
        assertEquals(status, transaction.getStatus());
    }

}
