package com.dwallet.payment.infrastructure.adapter.web;

import lombok.experimental.UtilityClass;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.regex.Pattern;

import static java.nio.charset.StandardCharsets.UTF_8;

/**
 * Chữ ký dạng {@code t=<giây>,v1=<HMAC-SHA256 của "t.body">}.
 */
@UtilityClass
class WebhookSignature {

    private static final String ALGORITHM = "HmacSHA256";

    private static final Pattern FORMAT = Pattern.compile("t=(\\d{1,11}),v1=([0-9a-f]{64})");

    //kẻ nghe lén được một webhook không gửi lại được mãi
    private static final Duration MAX_AGE = Duration.ofSeconds(300);

    static boolean isValid(String signature, String body, Instant now, String secret) {
        var matcher = FORMAT.matcher(signature == null ? "" : signature);
        if (!matcher.matches()) {
            return false;
        }
        var timestamp = matcher.group(1);
        var age = Math.abs(now.getEpochSecond() - Long.parseLong(timestamp));
        //thời gian so sánh không phụ thuộc vào số ký tự đúng
        return age <= MAX_AGE.toSeconds() && MessageDigest.isEqual(
                hmac(timestamp + "." + body, secret), HexFormat.of().parseHex(matcher.group(2)));
    }

    private static byte[] hmac(String text, String secret) {
        try {
            var mac = Mac.getInstance(ALGORITHM);
            mac.init(new SecretKeySpec(secret.getBytes(UTF_8), ALGORITHM));
            return mac.doFinal(text.getBytes(UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

}
