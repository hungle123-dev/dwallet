package com.dwallet.transaction.application.domain.service;

import com.dwallet.transaction.application.domain.model.Currency;
import com.dwallet.transaction.application.domain.model.LimitPolicy;
import com.dwallet.transaction.application.domain.model.Party;
import com.dwallet.transaction.application.domain.model.PostingOutcome;
import com.dwallet.transaction.application.domain.model.Transaction;
import com.dwallet.transaction.application.domain.model.TransactionStatus;
import com.dwallet.transaction.application.domain.model.TransferCommand;
import com.dwallet.transaction.application.exception.AmountTooSmallException;
import com.dwallet.transaction.application.exception.IdempotencyKeyReusedException;
import com.dwallet.transaction.application.exception.KycRequiredException;
import com.dwallet.transaction.application.exception.LimitExceededException;
import com.dwallet.transaction.application.exception.RecipientNotFoundException;
import com.dwallet.transaction.application.exception.SelfTransferException;
import com.dwallet.transaction.application.exception.ServiceUnavailableException;
import com.dwallet.transaction.application.port.LimitUsagePort;
import com.dwallet.transaction.application.port.TransactionEventPort;
import com.dwallet.transaction.application.port.TransactionRepositoryPort;
import com.dwallet.transaction.application.port.UserServicePort;
import com.dwallet.transaction.application.port.WalletServicePort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TransferServiceTest {

    private static final Instant NOW = Instant.parse("2026-03-01T17:30:00Z");

    private final TransactionRepositoryPort repository = mock(TransactionRepositoryPort.class);

    private final UserServicePort users = mock(UserServicePort.class);

    private final WalletServicePort wallets = mock(WalletServicePort.class);

    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);

    private final LimitUsagePort limitUsage = mock(LimitUsagePort.class);

    private final TransactionEventPort events = mock(TransactionEventPort.class);

    private final LimitPolicy limits = new LimitPolicy(20_000_000, 50_000_000, 100_000_000);

    private final TransferService service = new TransferService(repository, users, wallets,
            new TransactionRecorder(repository, limitUsage, events, limits, clock), clock);

    private final UUID sender = UUID.randomUUID();

    private final UUID recipient = UUID.randomUUID();

    //giao dịch đã lưu, như database giữ nó
    private Transaction stored;

    @BeforeEach
    void setUp() {
        when(users.findByPhoneNumber("+84900000002"))
                .thenReturn(Optional.of(new Party(recipient, "Bob T***", "bob@example.com", "VERIFIED")));
        when(users.verifyPin(sender, "281947"))
                .thenReturn(new Party(sender, "Alice N***", "alice@example.com", "VERIFIED"));
        when(repository.create(any())).thenAnswer(invocation -> {
            Transaction transaction = invocation.getArgument(0);
            stored = transaction.toBuilder().id(UUID.randomUUID()).build();
            return Optional.of(stored);
        });
        when(repository.lock(any())).thenAnswer(invocation -> Optional.of(stored));
        when(limitUsage.reserveDay(any(), any(), anyLong(), anyLong())).thenReturn(true);
        when(limitUsage.reserveMonth(any(), any(), anyLong(), anyLong())).thenReturn(true);
        when(wallets.isAvailable()).thenReturn(true);
    }

    @Test
    void shouldCompleteWhenLedgerRecordsTheTransfer() {
        when(wallets.post(any())).thenReturn(PostingOutcome.posted());

        var result = service.transfer(command().build());

        assertEquals(TransactionStatus.COMPLETED, result.getStatus());
        assertEquals(NOW, result.getCompletedAt());
        assertEquals("Bob T***", result.getCounterpartyName());
        verify(repository).update(result);
    }

    @Test
    void shouldFailWhenLedgerRejects() {
        when(wallets.post(any())).thenReturn(PostingOutcome.rejected("INSUFFICIENT_FUNDS"));

        var result = service.transfer(command().build());

        assertEquals(TransactionStatus.FAILED, result.getStatus());
        assertEquals("INSUFFICIENT_FUNDS", result.getFailureCode());
    }

    @Test
    void shouldStayProcessingWhenResultIsUnknown() {
        when(wallets.post(any())).thenReturn(PostingOutcome.unknown());

        var result = service.transfer(command().build());

        assertEquals(TransactionStatus.PROCESSING, result.getStatus());
        assertNull(result.getCompletedAt());
        verify(repository, never()).update(any());
    }

    @Test
    void shouldReturnEarlierTransactionWithoutDoingItAgain() {
        //given transfer that was sent before
        when(wallets.post(any())).thenReturn(PostingOutcome.posted());
        var first = service.transfer(command().build());
        when(repository.findByIdempotencyKey(sender, "key")).thenReturn(Optional.of(first));

        //when it is sent again, even with another PIN
        var second = service.transfer(command().pin("000000").build());

        assertSame(first, second);
        verify(users, never()).verifyPin(sender, "000000");
    }

    @Test
    void shouldRejectKeyUsedForAnotherRequest() {
        when(wallets.post(any())).thenReturn(PostingOutcome.posted());
        var first = service.transfer(command().build());
        when(repository.findByIdempotencyKey(sender, "key")).thenReturn(Optional.of(first));

        for (var other : new TransferCommand[]{
                command().amount(2_000).build(),
                command().recipientPhone("+84900000003").build(),
                command().description("other").build()}) {
            assertThrows(IdempotencyKeyReusedException.class, () -> service.transfer(other));
        }
    }

    @Test
    void shouldReplayTransactionCreatedByConcurrentRequest() {
        //given same request that saved its transaction between the check and the insert
        when(wallets.post(any())).thenReturn(PostingOutcome.posted());
        var first = service.transfer(command().build());
        when(repository.findByIdempotencyKey(sender, "key"))
                .thenReturn(Optional.empty(), Optional.of(first));
        doReturn(Optional.empty()).when(repository).create(any());

        assertSame(first, service.transfer(command().build()));
    }

    @Test
    void shouldRejectAmountBelowMinimum() {
        assertThrows(AmountTooSmallException.class, () -> service.transfer(command().amount(999).build()));
        verify(users, never()).verifyPin(any(), any());
    }

    @Test
    void shouldRejectUnknownRecipient() {
        var command = command().recipientPhone("+84900000009").build();

        assertThrows(RecipientNotFoundException.class, () -> service.transfer(command));
        verify(repository, never()).create(any());
    }

    @Test
    void shouldRejectTransferToYourself() {
        when(users.findByPhoneNumber("+84900000002"))
                .thenReturn(Optional.of(new Party(sender, "Alice N***", "alice@example.com", "VERIFIED")));

        assertThrows(SelfTransferException.class, () -> service.transfer(command().build()));
        verify(users, never()).verifyPin(any(), any());
    }

    @Test
    void shouldSaveHashThatDoesNotDependOnPin() {
        when(wallets.post(any())).thenReturn(PostingOutcome.posted());
        when(users.verifyPin(sender, "640285"))
                .thenReturn(new Party(sender, "Alice N***", "alice@example.com", "VERIFIED"));
        var captor = ArgumentCaptor.forClass(Transaction.class);

        service.transfer(command().build());
        service.transfer(command().pin("640285").build());

        verify(repository, times(2)).create(captor.capture());
        assertEquals(captor.getAllValues().get(0).getRequestHash(), captor.getAllValues().get(1).getRequestHash());
    }

    @Test
    void shouldReserveOnDayInVietnamAndReleaseWhenLedgerRejects() {
        when(wallets.post(any())).thenReturn(PostingOutcome.rejected("INSUFFICIENT_FUNDS"));

        service.transfer(command().build());

        //2026-03-01T17:30Z is already the next day in Vietnam
        var day = LocalDate.of(2026, 3, 2);
        verify(limitUsage).reserveDay(sender, day, 150_000, 50_000_000);
        verify(limitUsage).reserveMonth(sender, day, 150_000, 100_000_000);
        verify(limitUsage).release(sender, day, 150_000);
    }

    @ParameterizedTest
    @ValueSource(strings = {"NONE", "PENDING", "REJECTED"})
    void shouldRejectSenderWhoIsNotVerified(String kycStatus) {
        when(users.verifyPin(sender, "281947"))
                .thenReturn(new Party(sender, "Alice N***", "alice@example.com", kycStatus));

        assertThrows(KycRequiredException.class, () -> service.transfer(command().build()));
        verify(repository, never()).create(any());
    }

    @Test
    void shouldRejectAmountOverLimitForOneTransfer() {
        var command = command().amount(20_000_001).build();

        assertThrows(LimitExceededException.class, () -> service.transfer(command));
        verify(repository, never()).create(any());
    }

    @Test
    void shouldNotPostWhenDailyLimitIsUsedUp() {
        when(limitUsage.reserveDay(any(), any(), anyLong(), anyLong())).thenReturn(false);

        assertThrows(LimitExceededException.class, () -> service.transfer(command().build()));
        verify(wallets, never()).post(any());
    }

    @Test
    void shouldSendPostingAgainUntilAnswerIsClear() {
        when(wallets.post(any())).thenReturn(PostingOutcome.unknown(), PostingOutcome.posted());

        var result = service.transfer(command().build());

        assertEquals(TransactionStatus.COMPLETED, result.getStatus());
        verify(wallets, times(2)).post(any());
    }

    @Test
    void shouldNotFailWhenRejectionComesAfterUnknownResult() {
        when(wallets.post(any()))
                .thenReturn(PostingOutcome.unknown(), PostingOutcome.rejected("INSUFFICIENT_FUNDS"));

        var result = service.transfer(command().build());

        assertEquals(TransactionStatus.PROCESSING, result.getStatus());
    }

    @Test
    void shouldTrustRejectionWhenEarlierAttemptWasNeverSent() {
        when(wallets.post(any()))
                .thenReturn(PostingOutcome.notSent(), PostingOutcome.rejected("INSUFFICIENT_FUNDS"));

        var result = service.transfer(command().build());

        assertEquals(TransactionStatus.FAILED, result.getStatus());
    }

    @Test
    void shouldGiveUpAfterThreeAttempts() {
        when(wallets.post(any())).thenReturn(PostingOutcome.unknown());

        service.transfer(command().build());

        verify(wallets, times(3)).post(any());
    }

    @Test
    void shouldStopSendingWhenLedgerBecomesUnavailable() {
        //given ledger that is paused after the transaction was created
        when(wallets.isAvailable()).thenReturn(true, false);
        when(wallets.post(any())).thenReturn(PostingOutcome.unknown());

        var result = service.transfer(command().build());

        assertEquals(TransactionStatus.PROCESSING, result.getStatus());
        verify(wallets, times(1)).post(any());
    }

    @Test
    void shouldNotCreateTransactionWhileLedgerIsUnavailable() {
        when(wallets.isAvailable()).thenReturn(false);

        assertThrows(ServiceUnavailableException.class, () -> service.transfer(command().build()));
        verify(users, never()).verifyPin(any(), any());
        verify(repository, never()).create(any());
    }

    private TransferCommand.TransferCommandBuilder command() {
        return TransferCommand.builder()
                .userId(sender)
                .idempotencyKey("key")
                .recipientPhone("+84900000002")
                .amount(150_000)
                .currency(Currency.VND)
                .pin("281947");
    }

}
