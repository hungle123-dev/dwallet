package com.dwallet.transaction.application.domain.service;

import com.dwallet.transaction.application.domain.model.LimitPolicy;
import com.dwallet.transaction.application.domain.model.Transaction;
import com.dwallet.transaction.application.domain.model.TransactionStatus;
import com.dwallet.transaction.application.port.LimitUsagePort;
import com.dwallet.transaction.application.port.TransactionEventPort;
import com.dwallet.transaction.application.port.TransactionRepositoryPort;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TransactionRecorderTest {

    private final TransactionRepositoryPort repository = mock(TransactionRepositoryPort.class);

    private final LimitUsagePort limitUsage = mock(LimitUsagePort.class);

    private final TransactionEventPort events = mock(TransactionEventPort.class);

    //the day after the transfer was made
    private final Clock clock = Clock.fixed(Instant.parse("2026-03-02T03:00:00Z"), ZoneOffset.UTC);

    private final TransactionRecorder recorder = new TransactionRecorder(repository, limitUsage, events,
            new LimitPolicy(new LimitPolicy.Limit(1, 1), new LimitPolicy.Limit(1, 1)), clock);

    @Test
    void shouldReleaseLimitOnceOnTheDayItWasReserved() {
        //given
        var transaction = Transaction.builder()
                .id(UUID.randomUUID())
                .userId(UUID.randomUUID())
                .amount(10_000)
                .status(TransactionStatus.PROCESSING)
                .createdAt(Instant.parse("2026-03-01T03:00:00Z"))
                .build();
        when(repository.lock(transaction.getId())).thenReturn(Optional.of(transaction));

        //when the request and the recovery job both report the rejection
        recorder.fail(transaction.getId(), "WALLET_LOCKED");
        recorder.fail(transaction.getId(), "WALLET_LOCKED");

        //then
        verify(limitUsage).release(transaction.getUserId(), LocalDate.of(2026, 3, 1), 10_000);
        verify(repository).update(transaction);
        verify(events).failed(transaction);
    }

}
