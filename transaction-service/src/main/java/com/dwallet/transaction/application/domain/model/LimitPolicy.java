package com.dwallet.transaction.application.domain.model;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Hạn mức (BR-03, BR-04) và ngưỡng phải xác thực khuôn mặt (BR-14), khai trong application.yaml.
 */
@ConfigurationProperties("dwallet.limits")
public record LimitPolicy(long perTransaction, long daily, long monthly,
                          long faceCheckPerTransaction, long faceCheckDaily) {

    public LimitPolicy {
        //giao dịch đầu tiên trong ngày hay trong tháng chỉ được so với hạn mức mỗi giao dịch
        if (perTransaction <= 0 || perTransaction > daily || daily > monthly) {
            throw new IllegalArgumentException("Limits must satisfy 0 < per-transaction <= daily <= monthly");
        }
        //thiếu cấu hình thì ngưỡng là 0; vẫn an toàn, nhưng chắc chắn là nhầm
        if (faceCheckPerTransaction <= 0 || faceCheckDaily <= 0) {
            throw new IllegalArgumentException("Face check thresholds must be greater than 0");
        }
    }

    /**
     * @param usedToday tổng trong ngày, đã gồm giao dịch này
     */
    public boolean requiresFaceCheck(long amount, long usedToday) {
        return amount > faceCheckPerTransaction || usedToday > faceCheckDaily;
    }

}
