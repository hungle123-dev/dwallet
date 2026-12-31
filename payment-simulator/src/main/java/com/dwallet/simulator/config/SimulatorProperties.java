package com.dwallet.simulator.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param publicUrl     địa chỉ người dùng mở được trang thanh toán
 * @param apiKey        bên gọi API phải gửi trong header X-Api-Key
 * @param webhookUrl    nơi nhận kết quả thanh toán
 * @param webhookSecret khóa ký webhook
 */
@ConfigurationProperties("simulator")
public record SimulatorProperties(String publicUrl, String apiKey, String webhookUrl, String webhookSecret) {

    private static final int MIN_SECRET_LENGTH = 32;

    public SimulatorProperties {
        if (apiKey.length() < MIN_SECRET_LENGTH || webhookSecret.length() < MIN_SECRET_LENGTH) {
            throw new IllegalArgumentException("API key and webhook secret need at least 32 characters");
        }
        //thiếu biến môi trường thì Spring để nguyên chữ "${WEBHOOK_URL}"
        if (!webhookUrl.startsWith("http://") && !webhookUrl.startsWith("https://")) {
            throw new IllegalArgumentException("Webhook URL must start with http:// or https://");
        }
    }

    //không in khóa
    @Override
    public String toString() {
        return "SimulatorProperties[publicUrl=" + publicUrl + ", webhookUrl=" + webhookUrl + "]";
    }

}
