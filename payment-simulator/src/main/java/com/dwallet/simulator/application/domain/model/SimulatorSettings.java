package com.dwallet.simulator.application.domain.model;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Lỗi cố ý, để thử xem hệ thống chịu được không. Khai trong application.yaml.
 *
 * @param failureRate        tỉ lệ chi hộ thất bại, từ 0 tới 1
 * @param webhookDelay       chờ trước khi gửi webhook
 * @param duplicateWebhook   gửi mỗi webhook hai lần
 * @param settlementMismatch file đối soát sai số tiền ở dòng đầu tiên
 */
@ConfigurationProperties("simulator.chaos")
public record SimulatorSettings(double failureRate, Duration webhookDelay, boolean duplicateWebhook,
                                boolean settlementMismatch) {

    public SimulatorSettings {
        if (!(failureRate >= 0 && failureRate <= 1)) {
            throw new IllegalArgumentException("Failure rate must be from 0 to 1");
        }
    }

}
