package com.dwallet.payment.infrastructure.adapter.messaging;

import com.dwallet.common.event.outbox.Outbox;
import com.dwallet.payment.application.domain.model.Currency;
import com.dwallet.payment.application.domain.model.Payment;
import com.dwallet.payment.application.port.PaymentEventPort;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
@AllArgsConstructor
public class PaymentEventPublisher implements PaymentEventPort {

    public static final String TOPIC = "payment.events.v1";

    private final Outbox outbox;

    @Override
    public void succeeded(Payment payment) {
        add(payment, "PaymentSucceeded", new PaymentSucceeded(
                payment.getTransactionId(),
                payment.getId(),
                payment.getSession().providerRef(),
                payment.getAmount(),
                payment.getCurrency()));
    }

    @Override
    public void failed(Payment payment) {
        add(payment, "PaymentFailed", new PaymentFailed(
                payment.getTransactionId(),
                payment.getId(),
                payment.getFailureReason()));
    }

    //key là id giao dịch, để mọi event của một giao dịch tới theo thứ tự
    private void add(Payment payment, String eventType, Object payload) {
        outbox.add(TOPIC, "Transaction", payment.getTransactionId(), eventType, payload);
    }

    private record PaymentSucceeded(UUID transactionId, UUID paymentId, String providerRef, long amount,
                                    Currency currency) {
    }

    private record PaymentFailed(UUID transactionId, UUID paymentId, String reason) {
    }

}
