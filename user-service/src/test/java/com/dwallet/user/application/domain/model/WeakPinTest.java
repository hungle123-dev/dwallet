package com.dwallet.user.application.domain.model;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WeakPinTest {

    @ParameterizedTest
    @ValueSource(strings = {"000000", "777777", "123456", "456789", "890123", "654321", "987654", "121212", "147258"})
    void shouldRecognisePinThatIsEasyToGuess(String pin) {
        assertTrue(WeakPin.matches(pin));
    }

    @ParameterizedTest
    @ValueSource(strings = {"281947", "112234", "135790"})
    void shouldAcceptOtherPin(String pin) {
        assertFalse(WeakPin.matches(pin));
    }

}
