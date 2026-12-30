package com.dwallet.common.crypto;

import org.springframework.security.crypto.encrypt.AesBytesEncryptor;
import org.springframework.security.crypto.encrypt.AesBytesEncryptor.CipherAlgorithm;
import org.springframework.security.crypto.encrypt.BytesEncryptor;
import org.springframework.security.crypto.keygen.KeyGenerators;

import javax.crypto.spec.SecretKeySpec;
import java.util.HexFormat;

import static java.nio.charset.StandardCharsets.UTF_8;

/**
 * Mã hóa dữ liệu nhạy cảm bằng AES-256-GCM. Cùng một chữ mỗi lần mã hóa ra một kết quả khác.
 */
public class AesGcmCipher {

    private static final int IV_BYTES = 12;

    private final BytesEncryptor encryptor;

    /**
     * @param hexKey 32 byte viết dạng hex
     */
    public AesGcmCipher(String hexKey) {
        //không kèm khóa vào lỗi
        if (!hexKey.matches("[0-9a-fA-F]{64}")) {
            throw new IllegalArgumentException("Encryption key must have 64 hexadecimal digits");
        }
        this.encryptor = new AesBytesEncryptor(
                new SecretKeySpec(HexFormat.of().parseHex(hexKey), "AES"),
                KeyGenerators.secureRandom(IV_BYTES),
                CipherAlgorithm.GCM);
    }

    public byte[] encrypt(String text) {
        return encryptor.encrypt(text.getBytes(UTF_8));
    }

    /**
     * @throws IllegalStateException nếu dữ liệu đã bị sửa hoặc được mã hóa bằng khóa khác
     */
    public String decrypt(byte[] encrypted) {
        return new String(encryptor.decrypt(encrypted), UTF_8);
    }

}
