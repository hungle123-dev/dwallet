package com.dwallet.user.application.domain.model;

public enum KycRejectReason {

    INVALID_ID_NUMBER,

    //số CCCD đã được xác minh cho tài khoản khác
    ID_NUMBER_TAKEN

}
