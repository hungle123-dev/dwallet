package com.dwallet.transaction.application.domain.model;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class LimitPolicyTest {

    @ParameterizedTest
    @CsvSource({
            "10000000, 20000000, false",
            "10000001, 10000001, true",
            "1000, 20000001, true"
    })
    void shouldRequireFaceCheckAboveEitherThreshold(long amount, long usedToday, boolean required) {
        var policy = new LimitPolicy(20_000_000, 50_000_000, 100_000_000, 10_000_000, 20_000_000);

        assertEquals(required, policy.requiresFaceCheck(amount, usedToday));
    }

    @Test
    void shouldRejectWrongConfiguration() {
        assertThrows(IllegalArgumentException.class, () -> new LimitPolicy(0, 50, 100, 10, 20));
        assertThrows(IllegalArgumentException.class, () -> new LimitPolicy(60, 50, 100, 10, 20));
        assertThrows(IllegalArgumentException.class, () -> new LimitPolicy(20, 101, 100, 10, 20));
        assertThrows(IllegalArgumentException.class, () -> new LimitPolicy(20, 50, 100, 0, 20));
        assertThrows(IllegalArgumentException.class, () -> new LimitPolicy(20, 50, 100, 10, 0));
    }

}
