package com.dwallet.transaction.application.domain.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertThrows;

class LimitPolicyTest {

    @Test
    void shouldRejectWrongConfiguration() {
        assertThrows(IllegalArgumentException.class, () -> new LimitPolicy(0, 50, 100));
        assertThrows(IllegalArgumentException.class, () -> new LimitPolicy(60, 50, 100));
        assertThrows(IllegalArgumentException.class, () -> new LimitPolicy(20, 101, 100));
    }

}
