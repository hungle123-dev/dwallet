package com.dwallet.wallet.application.domain.service;

import com.dwallet.wallet.application.domain.model.Account;
import com.dwallet.wallet.application.domain.model.AccountStatus;
import com.dwallet.wallet.application.domain.model.Direction;
import com.dwallet.wallet.application.domain.model.LedgerTransaction;
import com.dwallet.wallet.application.domain.model.Transfer;
import com.dwallet.wallet.application.exception.InvalidPostingException;
import com.dwallet.wallet.application.exception.SelfTransferException;
import com.dwallet.wallet.application.exception.WalletLockedException;
import com.dwallet.wallet.application.exception.WalletNotFoundException;
import com.dwallet.wallet.application.port.AccountRepositoryPort;
import com.dwallet.wallet.application.port.LedgerRepositoryPort;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static com.dwallet.wallet.application.domain.model.AccountStatus.ACTIVE;
import static com.dwallet.wallet.application.domain.model.AccountStatus.LOCKED;
import static com.dwallet.wallet.application.domain.model.AccountType.USER_WALLET;
import static com.dwallet.wallet.application.domain.model.Currency.VND;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PostingServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-26T08:30:00Z");

    private final AccountRepositoryPort accountPort = mock(AccountRepositoryPort.class);

    private final LedgerRepositoryPort ledgerPort = mock(LedgerRepositoryPort.class);

    private final PostingService service = new PostingService(
            accountPort, ledgerPort, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void shouldRecordTransfer() {
        //given sender and receiver
        var sender = wallet(ACTIVE, 500_000);
        var receiver = wallet(ACTIVE, 20_000);
        when(accountPort.lock(Set.of(sender.getOwnerId(), receiver.getOwnerId()), Set.of()))
                .thenReturn(List.of(sender, receiver));
        when(ledgerPort.create(any())).thenAnswer(invocation -> invocation.getArgument(0));

        //when money is transferred
        var result = service.transfer(transfer(sender, receiver, 150_000));

        //then sender is debited and receiver is credited with the same amount
        assertTrue(result.created());
        assertEntry(result.transaction(), 0, Direction.DEBIT, sender, 150_000, 350_000);
        assertEntry(result.transaction(), 1, Direction.CREDIT, receiver, 150_000, 170_000);
        assertEquals(NOW, result.transaction().getCreatedAt());

        //and new balances are saved
        verify(accountPort).update(sender);
        verify(accountPort).update(receiver);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void shouldNotTransferWhenEitherWalletIsLocked(boolean senderLocked) {
        //given one locked wallet
        var sender = wallet(senderLocked ? LOCKED : ACTIVE, 500_000);
        var receiver = wallet(senderLocked ? ACTIVE : LOCKED, 0);
        when(accountPort.lock(any(), any())).thenReturn(List.of(sender, receiver));

        //when money is transferred, then it is rejected
        assertThrows(WalletLockedException.class, () -> service.transfer(transfer(sender, receiver, 150_000)));

        //and nothing is recorded
        verify(ledgerPort, never()).create(any());
        verify(accountPort, never()).update(any());
    }

    @Test
    void shouldNotTransferToUserWithoutWallet() {
        //given receiver without wallet
        var sender = wallet(ACTIVE, 500_000);
        var receiver = wallet(ACTIVE, 0);
        when(accountPort.lock(any(), any())).thenReturn(List.of(sender));

        //when money is transferred, then it is rejected
        assertThrows(WalletNotFoundException.class, () -> service.transfer(transfer(sender, receiver, 150_000)));
    }

    @Test
    void shouldNotAcceptTransferToOneself() {
        //given user
        var user = wallet(ACTIVE, 500_000);

        //when user transfers to oneself, then it is rejected
        assertThrows(SelfTransferException.class, () -> transfer(user, user, 150_000));
    }

    @Test
    void shouldNotAcceptTransferWithoutAmount() {
        //given sender and receiver
        var sender = wallet(ACTIVE, 500_000);
        var receiver = wallet(ACTIVE, 0);

        //when nothing is transferred, then it is rejected
        assertThrows(InvalidPostingException.class, () -> transfer(sender, receiver, 0));
    }

    private void assertEntry(LedgerTransaction transaction, int index,
                             Direction direction, Account account, long amount, long balanceAfter) {
        var entry = transaction.getEntries().get(index);
        assertEquals(direction, entry.getDirection());
        assertEquals(account.getId(), entry.getAccountId());
        assertEquals(amount, entry.getAmount());
        assertEquals(balanceAfter, entry.getBalanceAfter());
    }

    private Transfer transfer(Account sender, Account receiver, long amount) {
        return new Transfer(UUID.randomUUID(), sender.getOwnerId(), receiver.getOwnerId(), amount, null);
    }

    private Account wallet(AccountStatus status, long balance) {
        return Account.builder().id(UUID.randomUUID()).ownerId(UUID.randomUUID()).type(USER_WALLET).currency(VND)
                .status(status).balance(balance).build();
    }

}
