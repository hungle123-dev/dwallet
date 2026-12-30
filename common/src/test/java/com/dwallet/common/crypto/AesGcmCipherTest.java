package com.dwallet.common.crypto;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AesGcmCipherTest {

    private static final String KEY = "0f".repeat(32);

    private final AesGcmCipher cipher = new AesGcmCipher(KEY);

    @Test
    void shouldDecryptWhatItEncrypted() {
        assertEquals("001099012345 ₫", cipher.decrypt(cipher.encrypt("001099012345 ₫")));
    }

    @Test
    void shouldNotShowTextOrRepeatItself() {
        var first = new String(cipher.encrypt("001099012345"), StandardCharsets.ISO_8859_1);
        var second = new String(cipher.encrypt("001099012345"), StandardCharsets.ISO_8859_1);

        assertFalse(first.contains("001099012345"));
        assertNotEquals(first, second);
    }

    @Test
    void shouldNotDecryptChangedData() {
        var encrypted = cipher.encrypt("001099012345");
        encrypted[encrypted.length - 1] ^= 1;

        assertThrows(IllegalStateException.class, () -> cipher.decrypt(encrypted));
    }

    @Test
    void shouldNotDecryptWithAnotherKey() {
        var encrypted = new AesGcmCipher("f0".repeat(32)).encrypt("001099012345");

        assertThrows(IllegalStateException.class, () -> cipher.decrypt(encrypted));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "0f0f0f0f0f0f0f0f0f0f0f0f0f0f0f0f", "not a key"})
    void shouldNotAcceptWeakOrMalformedKey(String key) {
        assertThrows(IllegalArgumentException.class, () -> new AesGcmCipher(key));
    }

}
