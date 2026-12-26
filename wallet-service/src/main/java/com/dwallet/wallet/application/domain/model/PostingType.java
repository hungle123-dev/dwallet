package com.dwallet.wallet.application.domain.model;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum PostingType {

    TRANSFER(true),

    //cổng thanh toán đã thu tiền của khách, nên ví khóa vẫn phải được cộng
    TOPUP_CREDIT(false);

    private final boolean activeWalletRequired;

}
