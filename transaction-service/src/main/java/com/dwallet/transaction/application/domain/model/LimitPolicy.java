package com.dwallet.transaction.application.domain.model;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Hạn mức chuyển tiền theo mức KYC (BR-03, BR-04), khai trong application.yaml.
 */
@ConfigurationProperties("dwallet.limits")
public record LimitPolicy(Limit unverified, Limit verified) {

    public record Limit(long perTransaction, long daily) {
    }

    public Limit of(String kycStatus) {
        return "VERIFIED".equals(kycStatus) ? verified : unverified;
    }

}
