package com.dwallet.payment.application.domain.model;

import java.util.Set;

public enum PaymentStatus {

    //chưa biết cổng thanh toán đã mở phiên hay chưa
    CREATED,

    //đã mở phiên, chờ người dùng trả tiền
    PENDING,

    SUCCEEDED,

    FAILED;

    //bảng chuyển trạng thái hợp lệ
    public boolean canMoveTo(PaymentStatus next) {
        var allowed = switch (this) {
            case CREATED -> Set.of(PENDING);
            case PENDING -> Set.of(SUCCEEDED, FAILED);
            case SUCCEEDED, FAILED -> Set.<PaymentStatus>of();
        };
        return allowed.contains(next);
    }

}
