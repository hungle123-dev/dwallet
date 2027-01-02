package com.dwallet.payment.application.domain.service;

import com.dwallet.payment.application.domain.model.Currency;
import com.dwallet.payment.application.domain.model.Payment;
import com.dwallet.payment.application.domain.model.PaymentStatus;
import com.dwallet.payment.application.domain.model.WebhookEvent;
import com.dwallet.payment.application.exception.IdempotencyKeyReusedException;
import com.dwallet.payment.application.exception.ProviderUnavailableException;
import com.dwallet.payment.application.port.PaymentCheckPort;
import com.dwallet.payment.application.port.PaymentProviderPort;
import com.dwallet.payment.application.port.PaymentRepositoryPort;
import com.dwallet.payment.application.port.PaymentWebPort;
import com.dwallet.payment.application.port.WebhookWebPort;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.util.UUID;

@Slf4j
@Service
@AllArgsConstructor
public class PaymentService implements PaymentWebPort, WebhookWebPort, PaymentCheckPort {

    private static final int BATCH = 50;

    private final PaymentRecorder recorder;

    private final PaymentRepositoryPort repositoryPort;

    private final PaymentProviderPort providerPort;

    private final Clock clock;

    //lưu trước khi gọi cổng: gọi xong mà chưa kịp lưu thì lần sau vẫn hỏi đúng phiên đó
    @Override
    public Payment openCheckout(UUID transactionId, long amount, Currency currency) {
        var payment = recorder.create(transactionId, amount, currency);
        if (!payment.isFor(amount, currency)) {
            throw new IdempotencyKeyReusedException(transactionId);
        }
        if (payment.getStatus() != PaymentStatus.CREATED) {
            return payment;
        }
        //không tự gọi lại: bên gọi sẽ gửi lại, hai nơi cùng thử lại thì số lời gọi nhân lên
        return recorder.open(payment.getId(), providerPort.openCheckout(payment));
    }

    @Override
    public void receive(WebhookEvent event) {
        recorder.receive(event);
    }

    //nhiều instance cùng hỏi một khoản cũng không sao: ghi kết quả có khóa dòng
    @Override
    public void checkPending() {
        for (var payment : repositoryPort.findToCheck(clock.instant(), BATCH)) {
            try {
                check(payment);
            } catch (RuntimeException e) {
                log.warn("Could not plan the next check of payment {}", payment.getId(), e);
            }
        }
    }

    private void check(Payment payment) {
        try {
            providerPort.findResult(payment).ifPresentOrElse(
                    result -> recorder.finish(payment.getId(), result),
                    () -> recorder.planNextCheck(payment.getId()));
        } catch (ProviderUnavailableException e) {
            log.warn("Payment provider did not tell the status of payment {}: {}",
                    payment.getId(), e.getCause().getMessage());
            recorder.retryCheck(payment.getId());
        } catch (RuntimeException e) {
            //dời lại, để một khoản hỏng không đứng mãi đầu hàng
            log.error("Could not record the status of payment {}", payment.getId(), e);
            recorder.retryCheck(payment.getId());
        }
    }

}
