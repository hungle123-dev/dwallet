package com.dwallet.payment.application.usecase;

public interface CheckPayments {

    //hỏi cổng thanh toán về những khoản chờ quá lâu, phòng khi webhook bị mất
    void checkPending();

}
