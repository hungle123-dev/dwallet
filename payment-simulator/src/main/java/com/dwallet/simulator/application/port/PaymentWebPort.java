package com.dwallet.simulator.application.port;

import com.dwallet.simulator.application.usecase.PayOut;
import com.dwallet.simulator.application.usecase.ReadPayments;
import com.dwallet.simulator.application.usecase.TakePayment;

public interface PaymentWebPort extends TakePayment, PayOut, ReadPayments {

}
