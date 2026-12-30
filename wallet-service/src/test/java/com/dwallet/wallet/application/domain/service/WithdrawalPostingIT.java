package com.dwallet.wallet.application.domain.service;

import com.dwallet.wallet.AbstractLedgerIT;
import com.dwallet.wallet.application.domain.model.Account;
import com.dwallet.wallet.application.domain.model.AccountType;
import com.dwallet.wallet.application.domain.model.LedgerEntry;
import com.dwallet.wallet.application.domain.model.PostingResult;
import com.dwallet.wallet.application.domain.model.Withdrawal;
import com.dwallet.wallet.application.exception.IdempotencyKeyReusedException;
import com.dwallet.wallet.application.exception.InsufficientFundsException;
import com.dwallet.wallet.application.exception.InvalidPostingException;
import com.dwallet.wallet.application.exception.InvalidStateTransitionException;
import com.dwallet.wallet.application.exception.WalletLockedException;
import com.dwallet.wallet.application.exception.WalletNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.stream.Stream;

import static com.dwallet.wallet.application.domain.model.AccountType.SYSTEM_FEE_REVENUE;
import static com.dwallet.wallet.application.domain.model.AccountType.SYSTEM_PAYOUT_SETTLEMENT;
import static com.dwallet.wallet.application.domain.model.AccountType.SYSTEM_WITHDRAW_SUSPENSE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WithdrawalPostingIT extends AbstractLedgerIT {

    private long suspense;

    private long payouts;

    private long fees;

    @BeforeEach
    void rememberSystemBalances() {
        suspense = balanceOf(SYSTEM_WITHDRAW_SUSPENSE);
        payouts = balanceOf(SYSTEM_PAYOUT_SETTLEMENT);
        fees = balanceOf(SYSTEM_FEE_REVENUE);
    }

    @Test
    void shouldHoldMoneyThenSettleIt() {
        //given user withdrawing money
        var wallet = walletWithBalance(500_000);
        var withdrawal = withdrawal(wallet);

        //when money is held, then it leaves the wallet together with the fee
        postingService.holdWithdrawal(withdrawal);
        assertEquals(396_700, balanceOf(wallet));
        assertSystemBalances(103_300, 0, 0);

        //when bank received the money, then the amount goes to the bank and the fee is earned
        var settled = postingService.settleWithdrawal(withdrawal).transaction();
        assertEquals(396_700, balanceOf(wallet));
        assertSystemBalances(0, 100_000, 3_300);
        assertEquals(100_000, settled.getAmount());
        assertEquals(3_300, settled.getFee());
        assertEquals(List.of(103_300L, 100_000L, 3_300L),
                settled.getEntries().stream().map(LedgerEntry::getAmount).toList());
    }

    @Test
    void shouldReturnAmountAndFeeWhenWithdrawalIsReleased() {
        //given held money
        var wallet = walletWithBalance(500_000);
        var withdrawal = withdrawal(wallet);
        postingService.holdWithdrawal(withdrawal);

        //when it is released
        postingService.releaseWithdrawal(withdrawal);

        //then user has everything back
        assertEquals(500_000, balanceOf(wallet));
        assertSystemBalances(0, 0, 0);
    }

    @Test
    void shouldNotRecordFeeLineWhenThereIsNoFee() {
        //given withdrawal without fee
        var wallet = walletWithBalance(100_000);
        var withdrawal = new Withdrawal(UUID.randomUUID(), wallet.getOwnerId(), 100_000, 0, null);
        postingService.holdWithdrawal(withdrawal);

        //when it is settled
        var settled = postingService.settleWithdrawal(withdrawal).transaction();

        //then only two lines are recorded
        assertEquals(2, settled.getEntries().size());
        assertSystemBalances(0, 100_000, 0);
    }

    @Test
    void shouldNotHoldWhenBalanceDoesNotCoverTheFee() {
        //given wallet with money for the amount only
        var wallet = walletWithBalance(100_000);

        //when money is held, then it is rejected
        assertThrows(InsufficientFundsException.class, () -> postingService.holdWithdrawal(withdrawal(wallet)));
        assertEquals(100_000, balanceOf(wallet));
        assertSystemBalances(0, 0, 0);
    }

    @Test
    void shouldNotHoldMoneyOfLockedWallet() {
        //given locked wallet
        var wallet = walletWithBalance(500_000);
        lockWallet(wallet);

        //when money is held, then it is rejected
        assertThrows(WalletLockedException.class, () -> postingService.holdWithdrawal(withdrawal(wallet)));
        assertEquals(500_000, balanceOf(wallet));
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void shouldEndWithdrawalOfWalletLockedLater(boolean released) {
        //given held money of a wallet that is locked afterwards
        var wallet = walletWithBalance(500_000);
        var withdrawal = withdrawal(wallet);
        postingService.holdWithdrawal(withdrawal);
        lockWallet(wallet);

        //when withdrawal ends, then it is recorded
        end(withdrawal, released);
        assertEquals(released ? 500_000 : 396_700, balanceOf(wallet));
        assertEquals(suspense, balanceOf(SYSTEM_WITHDRAW_SUSPENSE));
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void shouldNotEndWithdrawalWithoutHeldMoney(boolean released) {
        //given money held for someone else
        postingService.holdWithdrawal(withdrawal(walletWithBalance(500_000)));
        var wallet = walletWithBalance(0);

        //when withdrawal that never held money ends, then it is rejected
        assertThrows(InvalidStateTransitionException.class, () -> end(withdrawal(wallet), released));
        assertEquals(0, balanceOf(wallet));
        assertSystemBalances(103_300, 0, 0);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void shouldNotEndWithdrawalInBothWays(boolean releasedFirst) {
        //given ended withdrawal, and money held for someone else
        postingService.holdWithdrawal(withdrawal(walletWithBalance(500_000)));
        var wallet = walletWithBalance(500_000);
        var withdrawal = withdrawal(wallet);
        postingService.holdWithdrawal(withdrawal);
        end(withdrawal, releasedFirst);
        var balance = balanceOf(wallet);

        //when it ends in the other way, then it is rejected
        assertThrows(InvalidStateTransitionException.class, () -> end(withdrawal, !releasedFirst));
        assertEquals(balance, balanceOf(wallet));
        assertEquals(suspense + 103_300, balanceOf(SYSTEM_WITHDRAW_SUSPENSE));
    }

    //99000 + 4300 has the same total as the held money
    @ParameterizedTest
    @CsvSource({
            "100001, 3300, true", "100000, 3301, true", "99000, 4300, true",
            "100001, 3300, false", "100000, 3301, false", "99000, 4300, false"
    })
    void shouldNotEndWithdrawalWithDifferentAmountOrFee(long amount, long fee, boolean released) {
        //given held money
        var wallet = walletWithBalance(500_000);
        var withdrawal = withdrawal(wallet);
        postingService.holdWithdrawal(withdrawal);

        //when withdrawal ends with other numbers, then it is rejected
        var different = new Withdrawal(withdrawal.referenceId(), wallet.getOwnerId(), amount, fee, null);
        assertThrows(InvalidPostingException.class, () -> end(different, released));
        assertEquals(396_700, balanceOf(wallet));
        assertSystemBalances(103_300, 0, 0);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void shouldNotEndWithdrawalOfAnotherUser(boolean released) {
        //given held money
        var withdrawal = withdrawal(walletWithBalance(500_000));
        postingService.holdWithdrawal(withdrawal);

        //when it ends on behalf of another user, then it is rejected
        var other = walletWithBalance(0);
        var different = new Withdrawal(withdrawal.referenceId(), other.getOwnerId(), 100_000, 3_300, null);
        assertThrows(InvalidPostingException.class, () -> end(different, released));
        assertEquals(0, balanceOf(other));
        assertSystemBalances(103_300, 0, 0);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void shouldNotEndWithdrawalOfUserWithoutWallet(boolean released) {
        //given user without wallet
        var withdrawal = new Withdrawal(UUID.randomUUID(), UUID.randomUUID(), 100_000, 3_300, null);

        //when withdrawal ends, then it is rejected
        assertThrows(WalletNotFoundException.class, () -> end(withdrawal, released));
    }

    @Test
    void shouldNotAllowFeeOfTransferInDatabase() {
        //when transfer with fee is recorded directly in the database, then it is rejected
        var exception = assertThrows(DataIntegrityViolationException.class, () -> jdbcTemplate.update("""
                INSERT INTO ledger_transactions (id, reference_id, posting_type, currency, amount, fee, created_at)
                VALUES (gen_random_uuid(), gen_random_uuid(), 'TRANSFER', 'VND', 1000, 1, now())
                """));
        assertTrue(exception.getMessage().contains("chk_ledger_transactions_fee"));
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void shouldRecordEachStepOnlyOnceWhenSentAgain(boolean released) {
        //given ended withdrawal
        var wallet = walletWithBalance(500_000);
        var withdrawal = withdrawal(wallet);
        var held = postingService.holdWithdrawal(withdrawal);
        var ended = end(withdrawal, released);

        //when both steps are sent again
        var heldAgain = postingService.holdWithdrawal(withdrawal);
        var endedAgain = end(withdrawal, released);

        //then original results are returned
        assertFalse(heldAgain.created());
        assertFalse(endedAgain.created());
        assertEquals(held.transaction(), heldAgain.transaction());
        assertEquals(ended.transaction(), endedAgain.transaction());
        assertEquals(2, recordedPostings(withdrawal.referenceId()));
        assertEquals(released ? 500_000 : 396_700, balanceOf(wallet));
    }

    @Test
    void shouldRejectHoldReusedWithDifferentFee() {
        //given held money
        var wallet = walletWithBalance(500_000);
        var withdrawal = withdrawal(wallet);
        postingService.holdWithdrawal(withdrawal);

        //when same reference holds the same total with another fee, then it is rejected
        var different = new Withdrawal(withdrawal.referenceId(), wallet.getOwnerId(), 99_000, 4_300, null);
        assertThrows(IdempotencyKeyReusedException.class, () -> postingService.holdWithdrawal(different));
    }

    @Test
    void shouldEndWithdrawalOnlyOnceWhenReleasedAndSettledAtTheSameTime() throws Exception {
        //given held money of many withdrawals, enough in the common account to end any of them twice
        var withdrawals = Stream.generate(() -> withdrawal(walletWithBalance(103_300))).limit(20).toList();
        withdrawals.forEach(postingService::holdWithdrawal);

        //when every withdrawal is released and settled at the same time
        var tasks = withdrawals.stream()
                .flatMap(withdrawal -> Stream.<Callable<PostingResult>>of(
                        () -> postingService.releaseWithdrawal(withdrawal),
                        () -> postingService.settleWithdrawal(withdrawal)))
                .toList();
        var outcomes = runTogether(tasks);

        //then each ends in exactly one way
        for (int i = 0; i < outcomes.size(); i += 2) {
            var pair = outcomes.subList(i, i + 2);
            assertEquals(1, pair.stream().filter(PostingResult.class::isInstance).count());
            assertEquals(1, pair.stream().filter(InvalidStateTransitionException.class::isInstance).count());
        }
        assertEquals(suspense, balanceOf(SYSTEM_WITHDRAW_SUSPENSE));
    }

    private PostingResult end(Withdrawal withdrawal, boolean released) {
        return released
                ? postingService.releaseWithdrawal(withdrawal)
                : postingService.settleWithdrawal(withdrawal);
    }

    private Withdrawal withdrawal(Account wallet) {
        return new Withdrawal(UUID.randomUUID(), wallet.getOwnerId(), 100_000, 3_300, null);
    }

    //compared with balances before the test
    private void assertSystemBalances(long suspenseChange, long payoutChange, long feeChange) {
        assertEquals(suspense + suspenseChange, balanceOf(SYSTEM_WITHDRAW_SUSPENSE));
        assertEquals(payouts + payoutChange, balanceOf(SYSTEM_PAYOUT_SETTLEMENT));
        assertEquals(fees + feeChange, balanceOf(SYSTEM_FEE_REVENUE));
    }

    private long balanceOf(AccountType type) {
        return jdbcTemplate.queryForObject(
                "SELECT balance FROM accounts WHERE account_type = ?", Long.class, type.name());
    }

}
