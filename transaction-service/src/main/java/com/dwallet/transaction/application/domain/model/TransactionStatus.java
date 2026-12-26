package com.dwallet.transaction.application.domain.model;

import java.util.Set;

public enum TransactionStatus {

    //đã kiểm xong, đang chờ biết sổ cái đã ghi hay chưa
    PROCESSING,

    COMPLETED,

    FAILED;

    //bảng chuyển trạng thái hợp lệ
    public boolean canMoveTo(TransactionStatus next) {
        var allowed = switch (this) {
            case PROCESSING -> Set.of(COMPLETED, FAILED);
            case COMPLETED, FAILED -> Set.<TransactionStatus>of();
        };
        return allowed.contains(next);
    }

}
