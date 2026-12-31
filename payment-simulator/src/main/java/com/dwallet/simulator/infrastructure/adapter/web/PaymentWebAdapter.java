package com.dwallet.simulator.infrastructure.adapter.web;

import com.dwallet.simulator.api.model.CheckoutRequestDTO;
import com.dwallet.simulator.api.model.PaymentDTO;
import com.dwallet.simulator.api.model.PayoutRequestDTO;
import com.dwallet.simulator.application.domain.model.Payment;
import com.dwallet.simulator.application.port.PaymentWebPort;
import com.dwallet.simulator.config.SimulatorProperties;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.Optional;

@Component
@AllArgsConstructor
public class PaymentWebAdapter {

    private final PaymentWebPort port;

    private final SimulatorProperties properties;

    public PaymentDTO openCheckout(CheckoutRequestDTO request) {
        return toDTO(port.openCheckout(request.getReference(), request.getAmount().getAmount()));
    }

    //tài khoản nhận tiền chỉ được kiểm định dạng, không lưu và không ghi log
    public PaymentDTO payOut(PayoutRequestDTO request) {
        return toDTO(port.payOut(request.getReference(), request.getAmount().getAmount()));
    }

    public Optional<PaymentDTO> read(String reference) {
        return port.read(reference).map(this::toDTO);
    }

    public String readSettlement(LocalDate date) {
        return SettlementFile.write(port.readSettlement(date));
    }

    private PaymentDTO toDTO(Payment payment) {
        return PaymentMapper.toDTO(payment, properties.publicUrl());
    }

}
