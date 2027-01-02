package com.dwallet.payment.application.port;

import com.dwallet.payment.application.domain.model.Payment;

public interface PaymentEventPort {

    void succeeded(Payment payment);

    void failed(Payment payment);

}
