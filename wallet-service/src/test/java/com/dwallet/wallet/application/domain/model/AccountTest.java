package com.dwallet.wallet.application.domain.model;

import com.dwallet.wallet.application.exception.InsufficientFundsException;
import com.dwallet.wallet.application.exception.WalletLockedException;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static com.dwallet.wallet.application.domain.model.AccountStatus.ACTIVE;
import static com.dwallet.wallet.application.domain.model.AccountStatus.LOCKED;
import static com.dwallet.wallet.application.domain.model.AccountType.SYSTEM_TOPUP_SETTLEMENT;
import static com.dwallet.wallet.application.domain.model.AccountType.USER_WALLET;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AccountTest {

    @Test
    void shouldWithdrawWholeBalance() {
        //given wallet
        var wallet = account(USER_WALLET, ACTIVE, 50_000);

        //when whole balance is withdrawn
        wallet.withdraw(50_000);

        //then wallet is empty and the movement got the next number
        assertEquals(0, wallet.getBalance());
        assertEquals(1, wallet.getLastSeq());
    }

    @Test
    void shouldNotWithdrawMoreThanBalance() {
        //given wallet
        var wallet = account(USER_WALLET, ACTIVE, 50_000);

        //when more than the balance is withdrawn, then it is rejected
        assertThrows(InsufficientFundsException.class, () -> wallet.withdraw(50_001));

        //and wallet is unchanged
        assertEquals(50_000, wallet.getBalance());
        assertEquals(0, wallet.getLastSeq());
    }

    @Test
    void shouldAllowNegativeBalanceForSettlementAccount() {
        //given settlement account
        var settlement = account(SYSTEM_TOPUP_SETTLEMENT, ACTIVE, 0);

        //when money is withdrawn
        settlement.withdraw(50_000);

        //then balance is negative
        assertEquals(-50_000, settlement.getBalance());
    }

    @Test
    void shouldNotOverflowBalance() {
        //given wallet with the highest possible balance
        var wallet = account(USER_WALLET, ACTIVE, Long.MAX_VALUE);

        //when more money is deposited, then it is rejected
        assertThrows(ArithmeticException.class, () -> wallet.deposit(1));
    }

    @Test
    void shouldAcceptActiveWallet() {
        //given active wallet
        var wallet = account(USER_WALLET, ACTIVE, 0);

        //when it is checked, then it is accepted
        assertDoesNotThrow(wallet::requireActive);
    }

    @Test
    void shouldRejectLockedWallet() {
        //given locked wallet
        var wallet = account(USER_WALLET, LOCKED, 0);

        //when it is checked, then it is rejected
        assertThrows(WalletLockedException.class, wallet::requireActive);
    }

    private Account account(AccountType type, AccountStatus status, long balance) {
        return Account.builder().id(UUID.randomUUID()).type(type).status(status).balance(balance).build();
    }

}
