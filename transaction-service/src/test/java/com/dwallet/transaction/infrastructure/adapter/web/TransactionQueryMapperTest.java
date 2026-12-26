package com.dwallet.transaction.infrastructure.adapter.web;

import com.dwallet.transaction.application.domain.model.TransactionPosition;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

class TransactionQueryMapperTest {

    @Test
    void shouldCoverWholeDaysInVietnam() {
        var day = LocalDate.of(2026, 3, 1);

        var query = TransactionQueryMapper.toQuery(null, null, day, day, 20, null);

        assertEquals(Instant.parse("2026-02-28T17:00:00Z"), query.from());
        assertEquals(Instant.parse("2026-03-01T17:00:00Z"), query.to());
    }

    @Test
    void shouldReadBackItsOwnCursor() {
        var position = new TransactionPosition(Instant.parse("2026-03-01T10:00:00.123456Z"), UUID.randomUUID());

        var query = TransactionQueryMapper.toQuery(
                null, null, null, null, 20, TransactionQueryMapper.encode(position));

        assertEquals(position, query.before());
    }

    @Test
    void shouldAcceptDaysFarFromToday() {
        assertDoesNotThrow(
                () -> TransactionQueryMapper.toQuery(null, null, LocalDate.MIN, LocalDate.MAX, 20, null));
    }

}
