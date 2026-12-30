package com.dwallet.wallet.application.domain.model;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum PostingType {

    TRANSFER(true),

    //cổng thanh toán đã thu tiền của khách, nên ví khóa vẫn phải được cộng
    TOPUP_CREDIT(false),

    WITHDRAW_HOLD(true),

    //hoàn tiền không được thất bại, nếu không tiền kẹt ở tài khoản tạm giữ
    WITHDRAW_RELEASE(false),

    //chỉ đụng tài khoản hệ thống
    WITHDRAW_SETTLE(false);

    private final boolean activeWalletRequired;

}
