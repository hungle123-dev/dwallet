package com.dwallet.user.application.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

@Getter
@Builder
@AllArgsConstructor
public class TransactionPin {

    public static final int MAX_ATTEMPTS = 5;

    private static final Duration LOCK_TIME = Duration.ofMinutes(30);

    private final UUID userId;

    private String hash;

    private int failedAttempts;

    private Instant lockedUntil;

    public boolean isLockedAt(Instant now) {
        return lockedUntil != null && now.isBefore(lockedUntil);
    }

    public int remainingAttempts() {
        return MAX_ATTEMPTS - failedAttempts;
    }

    //lần sai thứ 5 liên tiếp thì khóa; hết hạn khóa thì đếm lại từ đầu
    public void recordFailure(Instant now) {
        if (lockedUntil != null && !isLockedAt(now)) {
            clearFailures();
        }
        failedAttempts++;
        if (failedAttempts >= MAX_ATTEMPTS) {
            lockedUntil = now.plus(LOCK_TIME);
        }
    }

    public void clearFailures() {
        failedAttempts = 0;
        lockedUntil = null;
    }

    public void changeHash(String hash) {
        this.hash = hash;
    }

}
