package com.dwallet.payment.application.usecase;

import com.dwallet.payment.application.domain.model.Currency;
import com.dwallet.payment.application.domain.model.Payment;

import java.util.UUID;

public interface OpenCheckout {

    /**
     * Gọi lại với cùng giao dịch thì trả về phiên đã mở.
     */
    Payment openCheckout(UUID transactionId, long amount, Currency currency);

}
