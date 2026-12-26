package com.dwallet.transaction.application.domain.model;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.Instant;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LimitDateTest {

    @ParameterizedTest
    @CsvSource({
            "2026-03-01T16:59:59Z, 2026-03-01",
            "2026-03-01T17:00:00Z, 2026-03-02"
    })
    void shouldStartNewDayAtMidnightInVietnam(Instant createdAt, LocalDate date) {
        assertEquals(date, Transaction.builder().createdAt(createdAt).build().limitDate());
    }

}
