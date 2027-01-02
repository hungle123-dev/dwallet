package com.dwallet.payment.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param url           địa chỉ API của cổng thanh toán giả lập
 * @param apiKey        khóa để gọi API đó
 * @param webhookSecret khóa kiểm chữ ký webhook: ai có khóa này thì giả được "đã trả tiền"
 */
@ConfigurationProperties("dwallet.simulator")
public record SimulatorProperties(String url, String apiKey, String webhookSecret) {

    private static final int MIN_SECRET_LENGTH = 32;

    //thiếu biến môi trường thì Spring để nguyên chữ "${WEBHOOK_SECRET}"
    public SimulatorProperties {
        if (apiKey.length() < MIN_SECRET_LENGTH || webhookSecret.length() < MIN_SECRET_LENGTH) {
            throw new IllegalArgumentException("API key and webhook secret need at least 32 characters");
        }
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            throw new IllegalArgumentException("Simulator URL must start with http:// or https://");
        }
    }

    //không in khóa
    @Override
    public String toString() {
        return "SimulatorProperties[url=" + url + "]";
    }

}
