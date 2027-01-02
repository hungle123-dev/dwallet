package com.dwallet.payment.infrastructure.adapter.job;

import com.dwallet.payment.application.port.PaymentCheckPort;
import lombok.AllArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

@Component
@AllArgsConstructor
public class PaymentCheckJob {

    private final PaymentCheckPort port;

    @Scheduled(initialDelay = 1, fixedDelay = 1, timeUnit = TimeUnit.MINUTES)
    public void checkPending() {
        port.checkPending();
    }

}
