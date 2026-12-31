package com.dwallet.simulator.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SimulatorPropertiesTest {

    private static final String KEY = "k".repeat(32);

    private static final String SECRET = "s".repeat(32);

    @ParameterizedTest
    @CsvSource({
            "0, 32, http://localhost",
            "32, 31, http://localhost",
            "32, 32, ${WEBHOOK_URL}",
            "32, 32, ''"
    })
    void shouldRejectMissingSettings(int keyLength, int secretLength, String webhookUrl) {
        assertThrows(IllegalArgumentException.class, () -> new SimulatorProperties(
                "http://localhost", KEY.substring(0, keyLength), webhookUrl, SECRET.substring(0, secretLength)));
    }

    @Test
    void shouldNotPrintSecrets() {
        var text = new SimulatorProperties("http://localhost", KEY, "http://localhost", SECRET).toString();

        assertFalse(text.contains(KEY));
        assertFalse(text.contains(SECRET));
    }

}
