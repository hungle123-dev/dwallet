package com.dwallet.user.application.domain.model;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TransactionPinTest {

    private static final Instant NOW = Instant.parse("2026-03-01T00:00:00Z");

    private final TransactionPin pin = TransactionPin.builder().build();

    @Test
    void shouldLockForThirtyMinutesOnFifthFailure() {
        for (int i = 0; i < 4; i++) {
            pin.recordFailure(NOW);
        }
        assertFalse(pin.isLockedAt(NOW));
        assertEquals(1, pin.remainingAttempts());

        pin.recordFailure(NOW);

        assertTrue(pin.isLockedAt(NOW.plus(Duration.ofMinutes(29))));
        assertFalse(pin.isLockedAt(NOW.plus(Duration.ofMinutes(30))));
    }

    @Test
    void shouldCountFromZeroAfterLockExpires() {
        for (int i = 0; i < 5; i++) {
            pin.recordFailure(NOW);
        }

        pin.recordFailure(NOW.plus(Duration.ofHours(1)));

        assertEquals(4, pin.remainingAttempts());
        assertFalse(pin.isLockedAt(NOW.plus(Duration.ofHours(1))));
    }

}
