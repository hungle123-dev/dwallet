package com.dwallet.transaction.infrastructure.adapter.job;

import com.dwallet.transaction.application.port.RecoveryPort;
import lombok.AllArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

@Component
@AllArgsConstructor
public class RecoveryJob {

    private final RecoveryPort port;

    @Scheduled(initialDelay = 1, fixedDelay = 1, timeUnit = TimeUnit.MINUTES)
    public void recoverStuckTransfers() {
        port.recoverStuck();
    }

    @Scheduled(initialDelay = 1, fixedDelay = 60, timeUnit = TimeUnit.MINUTES)
    public void forgetOldIdempotencyKeys() {
        port.forgetOldIdempotencyKeys();
    }

}
