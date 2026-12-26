package com.dwallet.wallet.application.domain.model;

import com.dwallet.wallet.application.exception.InsufficientFundsException;
import com.dwallet.wallet.application.exception.WalletLockedException;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.util.UUID;

@Getter
@Builder
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class Account {

    private final UUID id;

    //trống nếu là tài khoản hệ thống
    private final UUID ownerId;

    private final AccountType type;

    private final Currency currency;

    private final AccountStatus status;

    private long balance;

    //số thứ tự của bút toán gần nhất trên tài khoản này
    private long lastSeq;

    public void withdraw(long amount) {
        if (!type.isNegativeAllowed() && balance < amount) {
            throw new InsufficientFundsException(id);
        }
        balance = Math.subtractExact(balance, amount);
        lastSeq++;
    }

    public void deposit(long amount) {
        balance = Math.addExact(balance, amount);
        lastSeq++;
    }

    public void requireActive() {
        if (status != AccountStatus.ACTIVE) {
            throw new WalletLockedException(id);
        }
    }

}
