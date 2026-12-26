package com.dwallet.wallet.application.domain.model;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum AccountType {

    USER_WALLET(false),
    SYSTEM_TOPUP_SETTLEMENT(true),
    SYSTEM_PAYOUT_SETTLEMENT(true),
    SYSTEM_WITHDRAW_SUSPENSE(false),
    SYSTEM_FEE_REVENUE(false);

    private final boolean negativeAllowed;

}
