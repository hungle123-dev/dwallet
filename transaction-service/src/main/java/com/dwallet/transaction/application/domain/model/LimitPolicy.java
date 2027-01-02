package com.dwallet.transaction.application.domain.model;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Hạn mức (BR-03, BR-04), khai trong application.yaml.
 */
@ConfigurationProperties("dwallet.limits")
public record LimitPolicy(long perTransaction, long daily, long monthly) {

    public LimitPolicy {
        //giao dịch đầu tiên trong ngày hay trong tháng chỉ được so với hạn mức mỗi giao dịch
        if (perTransaction <= 0 || perTransaction > daily || daily > monthly) {
            throw new IllegalArgumentException("Limits must satisfy 0 < per-transaction <= daily <= monthly");
        }
    }

}
