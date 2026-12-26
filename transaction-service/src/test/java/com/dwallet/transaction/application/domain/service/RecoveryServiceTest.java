package com.dwallet.transaction.application.domain.service;

import com.dwallet.transaction.application.domain.model.PostingOutcome;
import com.dwallet.transaction.application.domain.model.Transaction;
import com.dwallet.transaction.application.port.TransactionRepositoryPort;
import com.dwallet.transaction.application.port.WalletServicePort;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class RecoveryServiceTest {

    private static final Instant NOW = Instant.parse("2026-03-01T12:00:00Z");

    private final TransactionRepositoryPort repository = mock(TransactionRepositoryPort.class);

    private final WalletServicePort wallets = mock(WalletServicePort.class);

    private final TransactionRecorder recorder = mock(TransactionRecorder.class);

    private final RecoveryService service =
            new RecoveryService(repository, wallets, recorder, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void shouldFinishStuckTransactionsAccordingToTheLedger() {
        var posted = stuck();
        var rejected = stuck();
        var unknown = stuck();
        var broken = stuck();
        when(repository.findProcessingBefore(NOW.minusSeconds(300), 100))
                .thenReturn(List.of(broken, posted, rejected, unknown));
        when(wallets.post(broken)).thenThrow(new IllegalStateException("broken"));
        when(wallets.post(posted)).thenReturn(PostingOutcome.posted());
        when(wallets.post(rejected)).thenReturn(PostingOutcome.rejected("WALLET_LOCKED"));
        when(wallets.post(unknown)).thenReturn(PostingOutcome.unknown());

        service.recoverStuck();

        //one broken transaction does not stop the others
        verify(recorder).complete(posted.getId());
        verify(recorder).fail(rejected.getId(), "WALLET_LOCKED");
        verify(recorder).postpone(unknown.getId());
        verifyNoMoreInteractions(recorder);
    }

    @Test
    void shouldForgetKeysOlderThanOneDay() {
        service.forgetOldIdempotencyKeys();

        verify(repository).removeIdempotencyKeysBefore(NOW.minusSeconds(86_400));
        verifyNoInteractions(wallets);
    }

    private Transaction stuck() {
        return Transaction.builder().id(UUID.randomUUID()).build();
    }

}
