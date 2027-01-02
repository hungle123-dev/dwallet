package com.dwallet.payment.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SimulatorPropertiesTest {

    private static final String SECRET = "s".repeat(32);

    @ParameterizedTest
    @CsvSource({
            "${SIMULATOR_URL}, 32, 32",
            "http://localhost, 31, 32",
            "http://localhost, 32, 31"
    })
    void shouldNotStartWithBadSettings(String url, int keyLength, int secretLength) {
        assertThrows(IllegalArgumentException.class,
                () -> new SimulatorProperties(url, "k".repeat(keyLength), "s".repeat(secretLength)));
    }

    @Test
    void shouldNotPrintSecrets() {
        assertFalse(new SimulatorProperties("http://localhost", SECRET, SECRET).toString().contains(SECRET));
    }

}
