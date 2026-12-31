package com.dwallet.simulator.application.port;

import com.dwallet.simulator.application.domain.model.Payment;

public interface WebhookPort {

    //gửi lại cho tới khi bên nhận trả 200
    void announce(Payment payment);

}
