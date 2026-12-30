package com.dwallet.user.infrastructure.adapter.persistence;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.security.GeneralSecurityException;
import java.util.HexFormat;

import static java.nio.charset.StandardCharsets.UTF_8;

/**
 * Mã băm HMAC-SHA256, để so sánh mà không cần giữ bản gốc. Phải có khóa: số CCCD ít khả năng nên băm thường dễ bị dò.
 */
@Component
public class KeyedHash {

    private static final String ALGORITHM = "HmacSHA256";

    private static final int MIN_KEY_LENGTH = 32;

    private final SecretKeySpec key;

    public KeyedHash(@Value("${dwallet.kyc.hash-key}") String key) {
        if (key.length() < MIN_KEY_LENGTH) {
            throw new IllegalArgumentException("Hash key must have at least " + MIN_KEY_LENGTH + " characters");
        }
        this.key = new SecretKeySpec(key.getBytes(UTF_8), ALGORITHM);
    }

    public String of(String text) {
        try {
            var mac = Mac.getInstance(ALGORITHM);
            mac.init(key);
            return HexFormat.of().formatHex(mac.doFinal(text.getBytes(UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

}
