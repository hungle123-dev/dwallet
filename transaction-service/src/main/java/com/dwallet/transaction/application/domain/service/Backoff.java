package com.dwallet.transaction.application.domain.service;

import java.time.Duration;
import java.util.concurrent.ThreadLocalRandom;

//giãn cách tăng dần và lệch ngẫu nhiên, để các request không gửi lại cùng một lúc
public final class Backoff {

    private Backoff() {
    }

    public static void pause(int attempt) {
        try {
            Thread.sleep(Duration.ofMillis(attempt * ThreadLocalRandom.current().nextLong(100, 200)));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

}
