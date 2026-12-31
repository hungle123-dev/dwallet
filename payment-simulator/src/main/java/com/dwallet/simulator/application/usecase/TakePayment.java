package com.dwallet.simulator.application.usecase;

import com.dwallet.simulator.application.domain.model.Payment;

import java.util.Optional;

public interface TakePayment {

    Payment openCheckout(String reference, long amount);

    Optional<Payment> readCheckout(String checkoutId);

    /**
     * Người dùng trả tiền, hoặc trả tiền thất bại. Đã có kết quả thì giữ nguyên.
     *
     * @return trống nếu không có phiên này
     */
    Optional<Payment> finishCheckout(String checkoutId, boolean paid);

}
