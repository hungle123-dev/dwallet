package com.dwallet.payment.infrastructure.adapter.web;

import com.dwallet.payment.api.model.CheckoutDTO;
import com.dwallet.payment.api.model.CheckoutRequestDTO;
import com.dwallet.payment.application.domain.model.Currency;
import com.dwallet.payment.application.port.PaymentWebPort;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@AllArgsConstructor
public class PaymentWebAdapter {

    private final PaymentWebPort port;

    public CheckoutDTO openCheckout(CheckoutRequestDTO request) {
        var money = request.getAmount();
        var payment = port.openCheckout(
                request.getTransactionId(), money.getAmount(), Currency.valueOf(money.getCurrency().name()));
        return new CheckoutDTO()
                .paymentId(payment.getId())
                .checkoutUrl(payment.getSession().checkoutUrl());
    }

}
