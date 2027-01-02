package com.dwallet.payment.application.domain.service;

import com.dwallet.payment.application.domain.model.CheckoutSession;
import com.dwallet.payment.application.domain.model.Currency;
import com.dwallet.payment.application.domain.model.Payment;
import com.dwallet.payment.application.domain.model.PaymentResult;
import com.dwallet.payment.application.domain.model.PaymentStatus;
import com.dwallet.payment.application.domain.model.WebhookEvent;
import com.dwallet.payment.application.exception.SessionNotFoundException;
import com.dwallet.payment.application.port.PaymentEventPort;
import com.dwallet.payment.application.port.PaymentRepositoryPort;
import com.dwallet.payment.application.port.WebhookEventPort;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.UUID;
import java.util.function.Consumer;

//giữ ranh giới transaction của database, để không transaction nào mở trong lúc gọi cổng thanh toán
@Slf4j
@Service
@AllArgsConstructor
public class PaymentRecorder {

    private final PaymentRepositoryPort repositoryPort;

    private final WebhookEventPort webhookPort;

    private final PaymentEventPort eventPort;

    private final Clock clock;

    @Transactional
    public Payment create(UUID transactionId, long amount, Currency currency) {
        return repositoryPort.createIfAbsent(Payment.builder()
                .transactionId(transactionId)
                .amount(amount)
                .currency(currency)
                .status(PaymentStatus.CREATED)
                .createdAt(clock.instant())
                .build());
    }

    //hai request cùng mở thì nhận cùng một phiên, request sau không ghi đè
    @Transactional
    public Payment open(UUID id, CheckoutSession session) {
        return changeWhen(PaymentStatus.CREATED, id, payment -> payment.open(session, clock.instant()));
    }

    //chưa biết phiên này thì lỗi làm mất luôn dòng webhook vừa lưu: giữ lại thì lần gửi sau bị coi là trùng
    @Transactional
    public void receive(WebhookEvent event) {
        if (!webhookPort.saveIfAbsent(event)) {
            return;
        }
        var payment = repositoryPort.lockBySessionId(event.sessionId()).orElseThrow(SessionNotFoundException::new);
        finish(payment, event.result());
    }

    @Transactional
    public void finish(UUID id, PaymentResult result) {
        var payment = repositoryPort.lock(id).orElseThrow();
        finish(payment, result);
        //kết quả bị từ chối vì sai số tiền: hỏi thưa dần, để không báo lại mỗi phút
        if (payment.getStatus() == PaymentStatus.PENDING) {
            payment.planNextCheck(clock.instant());
            repositoryPort.update(payment);
        }
    }

    @Transactional
    public void planNextCheck(UUID id) {
        changeWhen(PaymentStatus.PENDING, id, payment -> payment.planNextCheck(clock.instant()));
    }

    @Transactional
    public void retryCheck(UUID id) {
        changeWhen(PaymentStatus.PENDING, id, payment -> payment.retryCheck(clock.instant()));
    }

    //webhook và job có thể cùng báo một kết quả: chỉ lần đầu được ghi, nên mỗi khoản thu chỉ có một event
    private void finish(Payment payment, PaymentResult result) {
        if (payment.getStatus() != PaymentStatus.PENDING) {
            if (result.succeeded() != (payment.getStatus() == PaymentStatus.SUCCEEDED)
                    || !payment.isFor(result.amount(), result.currency())) {
                log.error("Payment {} is {} but the provider now reports another result",
                        payment.getId(), payment.getStatus());
            }
            return;
        }
        //không tự quyết được số nào đúng, nên để nguyên cho người xử lý
        if (!payment.isFor(result.amount(), result.currency())) {
            log.error("Payment {} is for {} {} but the provider reports {} {}", payment.getId(),
                    payment.getAmount(), payment.getCurrency(), result.amount(), result.currency());
            return;
        }
        payment.finish(result);
        repositoryPort.update(payment);
        if (result.succeeded()) {
            eventPort.succeeded(payment);
        } else {
            eventPort.failed(payment);
        }
    }

    private Payment changeWhen(PaymentStatus expected, UUID id, Consumer<Payment> change) {
        var payment = repositoryPort.lock(id).orElseThrow();
        if (payment.getStatus() == expected) {
            change.accept(payment);
            repositoryPort.update(payment);
        }
        return payment;
    }

}
