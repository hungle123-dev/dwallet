package com.dwallet.simulator.application.usecase;

import com.dwallet.simulator.application.domain.model.Payment;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface ReadPayments {

    Optional<Payment> read(String reference);

    /**
     * @param date ngày có kết quả, giờ Việt Nam
     */
    List<Payment> readSettlement(LocalDate date);

}
