package com.dwallet.wallet.application.domain.model;

import com.dwallet.wallet.application.exception.InvalidPostingException;

import java.util.UUID;

/**
 * Một lần rút tiền: giữ tiền trước, rồi hoàn lại hoặc quyết toán. Cả ba bước đều mang cùng nội dung này.
 */
public record Withdrawal(UUID referenceId, UUID ownerId, long amount, long fee, String description)
        implements Posting {

    public Withdrawal {
        if (amount <= 0) {
            throw new InvalidPostingException("Amount must be greater than 0");
        }
        if (fee < 0) {
            throw new InvalidPostingException("Fee must not be negative");
        }
        //tổng bị tràn thành số âm thì trừ tiền lại hóa ra cộng tiền
        if (amount > Long.MAX_VALUE - fee) {
            throw new InvalidPostingException("Amount and fee are too large");
        }
    }

    public long total() {
        return amount + fee;
    }

}
