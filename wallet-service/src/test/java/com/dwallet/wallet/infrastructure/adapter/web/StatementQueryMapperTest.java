package com.dwallet.wallet.infrastructure.adapter.web;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

class StatementQueryMapperTest {

    @Test
    void shouldCoverWholeDaysInVietnam() {
        var day = LocalDate.of(2026, 3, 1);

        var query = StatementQueryMapper.toQuery(day, day, 20, null);

        assertEquals(Instant.parse("2026-02-28T17:00:00Z"), query.from());
        assertEquals(Instant.parse("2026-03-01T17:00:00Z"), query.to());
        assertEquals(Long.MAX_VALUE, query.beforeSeq());
    }

    @Test
    void shouldReadBackItsOwnCursor() {
        var cursor = StatementQueryMapper.encode(128L);

        assertEquals(128, StatementQueryMapper.toQuery(null, null, 20, cursor).beforeSeq());
    }

    @Test
    void shouldAcceptDaysFarFromToday() {
        assertDoesNotThrow(() -> StatementQueryMapper.toQuery(LocalDate.MIN, LocalDate.MAX, 20, null));
    }

}
