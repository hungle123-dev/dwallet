package com.dwallet.wallet.application.domain.service;

import com.dwallet.wallet.AbstractIT;
import com.dwallet.wallet.application.domain.model.PostingResult;
import com.dwallet.wallet.application.domain.model.Topup;
import com.dwallet.wallet.application.exception.IdempotencyKeyReusedException;
import com.dwallet.wallet.application.exception.InsufficientFundsException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PostingServiceIT extends AbstractIT {

    @AfterEach
    void shouldKeepLedgerBalanced() {
        //all balances add up to zero
        assertEquals(0L, jdbcTemplate.queryForObject("SELECT sum(balance) FROM accounts", Long.class));

        //every posting debits as much as it credits
        assertEquals(0, jdbcTemplate.queryForObject("""
                SELECT count(*) FROM (SELECT transaction_id FROM ledger_entries GROUP BY transaction_id
                    HAVING sum(CASE direction WHEN 'CREDIT' THEN amount ELSE -amount END) <> 0) unbalanced
                """, Integer.class));

        //and every balance equals the sum of its entries
        assertEquals(0, jdbcTemplate.queryForObject("""
                SELECT count(*) FROM accounts a WHERE a.balance <> (
                    SELECT coalesce(sum(CASE direction WHEN 'CREDIT' THEN amount ELSE -amount END), 0)
                    FROM ledger_entries e WHERE e.account_id = a.id)
                """, Integer.class));
    }

    @Test
    void shouldAcceptOnlyWhatTheBalanceCoversWhenManyTransfersRunAtOnce() throws Exception {
        //given sender with money for 50 transfers
        var sender = walletWithBalance(1_000_000);
        var receiver = walletWithBalance(0);

        //when 100 transfers run at the same time
        var tasks = new ArrayList<Callable<PostingResult>>();
        for (int i = 0; i < 100; i++) {
            tasks.add(() -> transfer(UUID.randomUUID(), sender, receiver, 20_000));
        }
        var outcomes = runTogether(tasks);

        //then exactly 50 are accepted and the others are rejected
        assertEquals(50, outcomes.stream().filter(PostingResult.class::isInstance).count());
        assertEquals(50, outcomes.stream().filter(InsufficientFundsException.class::isInstance).count());
        assertEquals(0, balanceOf(sender));
        assertEquals(1_000_000, balanceOf(receiver));
    }

    @Test
    void shouldNotDeadlockWhenUsersTransferToEachOther() throws Exception {
        //given two users
        var alice = walletWithBalance(1_000_000);
        var bob = walletWithBalance(1_000_000);

        //when they transfer to each other at the same time
        var tasks = new ArrayList<Callable<PostingResult>>();
        for (int i = 0; i < 100; i++) {
            tasks.add(() -> transfer(UUID.randomUUID(), alice, bob, 1_000));
            tasks.add(() -> transfer(UUID.randomUUID(), bob, alice, 1_000));
        }
        var outcomes = runTogether(tasks);

        //then every transfer is accepted
        assertEquals(List.of(), outcomes.stream().filter(Exception.class::isInstance).toList());
        assertEquals(1_000_000, balanceOf(alice));
        assertEquals(1_000_000, balanceOf(bob));
    }

    @Test
    void shouldRecordSameTransferOnlyOnceWhenSentAtTheSameTime() throws Exception {
        //given one transfer
        var sender = walletWithBalance(100_000);
        var receiver = walletWithBalance(0);
        var referenceId = UUID.randomUUID();

        //when it is sent many times at once
        var tasks = new ArrayList<Callable<PostingResult>>();
        for (int i = 0; i < 10; i++) {
            tasks.add(() -> transfer(referenceId, sender, receiver, 30_000));
        }
        var outcomes = runTogether(tasks).stream().map(PostingResult.class::cast).toList();

        //then it is recorded once and everyone gets the same result
        assertEquals(1, outcomes.stream().filter(PostingResult::created).count());
        assertEquals(1, outcomes.stream().map(PostingResult::transaction).distinct().count());
        assertEquals(1, recordedPostings(referenceId));
        assertEquals(70_000, balanceOf(sender));
    }

    @Test
    void shouldRejectReferenceReusedByOtherUsersAtTheSameTime() throws Exception {
        //given two unrelated transfers sharing one reference
        var referenceId = UUID.randomUUID();
        var tasks = new ArrayList<Callable<PostingResult>>();
        for (int i = 0; i < 5; i++) {
            var sender = walletWithBalance(50_000);
            var receiver = walletWithBalance(0);
            tasks.add(() -> transfer(referenceId, sender, receiver, 10_000));
        }

        //when they run at the same time
        var outcomes = runTogether(tasks);

        //then only one is recorded
        assertEquals(1, outcomes.stream().filter(PostingResult.class::isInstance).count());
        assertEquals(4, outcomes.stream().filter(IdempotencyKeyReusedException.class::isInstance).count());
        assertEquals(1, recordedPostings(referenceId));
    }

    @Test
    void shouldCreditLockedWalletWithPaidTopup() {
        //given locked wallet
        var wallet = walletWithBalance(0);
        lockWallet(wallet);

        //when paid money arrives
        postingService.topup(new Topup(UUID.randomUUID(), wallet.getOwnerId(), 500_000, null));

        //then it is credited
        assertEquals(500_000, balanceOf(wallet));
    }

    @Test
    void shouldReturnRecordedTransferEvenIfWalletIsLockedLater() {
        //given recorded transfer whose sender is locked afterwards
        var sender = walletWithBalance(100_000);
        var receiver = walletWithBalance(0);
        var referenceId = UUID.randomUUID();
        var recorded = transfer(referenceId, sender, receiver, 30_000);
        lockWallet(sender);

        //when it is sent again
        var result = transfer(referenceId, sender, receiver, 30_000);

        //then original result is returned
        assertFalse(result.created());
        assertEquals(recorded.transaction(), result.transaction());
        assertEquals(70_000, balanceOf(sender));
    }

    @Test
    void shouldRejectReferenceReusedInOppositeDirection() {
        //given recorded transfer
        var alice = walletWithBalance(100_000);
        var bob = walletWithBalance(100_000);
        var referenceId = UUID.randomUUID();
        transfer(referenceId, alice, bob, 30_000);

        //when same reference is used to send the money back, then it is rejected
        assertThrows(IdempotencyKeyReusedException.class, () -> transfer(referenceId, bob, alice, 30_000));
        assertEquals(70_000, balanceOf(alice));
    }

    @Test
    void shouldIgnoreDifferentDescriptionWhenSentAgain() {
        //given recorded topup
        var wallet = walletWithBalance(0);
        var referenceId = UUID.randomUUID();
        postingService.topup(new Topup(referenceId, wallet.getOwnerId(), 50_000, "first"));

        //when it is sent again with another description
        var result = postingService.topup(new Topup(referenceId, wallet.getOwnerId(), 50_000, "second"));

        //then original result is returned and money is credited once
        assertFalse(result.created());
        assertEquals("first", result.transaction().getDescription());
        assertEquals(50_000, balanceOf(wallet));
    }

    @Test
    void shouldNotAllowNegativeWalletBalanceInDatabase() {
        //given wallet
        var wallet = walletWithBalance(1_000);

        //when balance is set below zero directly in the database, then it is rejected
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbcTemplate.update("UPDATE accounts SET balance = -1 WHERE id = ?", wallet.getId()));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "UPDATE ledger_entries SET amount = 1",
            "DELETE FROM ledger_entries",
            "TRUNCATE ledger_entries",
            "UPDATE ledger_transactions SET amount = 1",
            "DELETE FROM ledger_transactions",
            "TRUNCATE ledger_transactions CASCADE"
    })
    void shouldNotAllowChangingRecordedEntries(String sql) {
        //given recorded posting
        walletWithBalance(1_000);

        //when it is changed directly in the database, then it is rejected
        var exception = assertThrows(DataAccessException.class, () -> jdbcTemplate.execute(sql));
        assertTrue(exception.getMostSpecificCause().getMessage().contains("is append-only"));
    }

}
