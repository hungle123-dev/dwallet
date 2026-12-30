package com.dwallet.user.config;

import com.dwallet.common.crypto.AesGcmCipher;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class CryptoConfig {

    @Bean
    public AesGcmCipher kycCipher(@Value("${dwallet.kyc.encryption-key}") String key) {
        return new AesGcmCipher(key);
    }

}
