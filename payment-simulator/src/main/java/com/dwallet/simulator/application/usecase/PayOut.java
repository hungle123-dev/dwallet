package com.dwallet.simulator.application.usecase;

import com.dwallet.simulator.application.domain.model.Payment;

public interface PayOut {

    //có kết quả ngay
    Payment payOut(String reference, long amount);

}
