package com.dwallet.simulator.infrastructure.adapter.web;

import com.dwallet.simulator.api.model.MoneyDTO;
import com.dwallet.simulator.api.model.PaymentDTO;
import com.dwallet.simulator.api.model.PaymentDirectionDTO;
import com.dwallet.simulator.api.model.PaymentStatusDTO;
import com.dwallet.simulator.application.domain.model.Direction;
import com.dwallet.simulator.application.domain.model.Payment;

import java.time.Instant;
import java.time.OffsetDateTime;

import static java.time.ZoneOffset.UTC;

public final class PaymentMapper {

    private PaymentMapper() {
    }

    public static PaymentDTO toDTO(Payment payment, String publicUrl) {
        return new PaymentDTO()
                .id(payment.id())
                .reference(payment.reference())
                .providerRef(payment.providerRef())
                .direction(PaymentDirectionDTO.valueOf(payment.direction().name()))
                .amount(new MoneyDTO().amount(payment.amount()).currency(MoneyDTO.CurrencyEnum.VND))
                .status(PaymentStatusDTO.valueOf(payment.status().name()))
                .failureReason(payment.failureReason())
                .checkoutUrl(payment.direction() == Direction.PAYIN ? publicUrl + "/checkout/" + payment.id() : null)
                .createdAt(toUtc(payment.createdAt()))
                .completedAt(payment.completedAt() == null ? null : toUtc(payment.completedAt()));
    }

    private static OffsetDateTime toUtc(Instant instant) {
        return instant.atOffset(UTC);
    }

}
