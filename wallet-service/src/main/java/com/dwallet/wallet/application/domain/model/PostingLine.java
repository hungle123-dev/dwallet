package com.dwallet.wallet.application.domain.model;

/**
 * Một dòng sắp ghi vào sổ cái.
 */
public record PostingLine(Direction direction, Account account, long amount) {

    public static PostingLine debit(Account account, long amount) {
        return new PostingLine(Direction.DEBIT, account, amount);
    }

    public static PostingLine credit(Account account, long amount) {
        return new PostingLine(Direction.CREDIT, account, amount);
    }

}
