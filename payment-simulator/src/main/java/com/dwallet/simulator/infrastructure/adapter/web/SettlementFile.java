package com.dwallet.simulator.infrastructure.adapter.web;

import com.dwallet.simulator.application.domain.model.Payment;

import java.util.List;

/**
 * File đối soát dạng CSV. Bên gọi chỉ đặt được chữ, số và dấu gạch trong mã, nên không có ô nào cần bọc ngoặc.
 */
public final class SettlementFile {

    private static final String HEADER = "provider_ref,reference,direction,amount,currency,status,completed_at\n";

    private SettlementFile() {
    }

    public static String write(List<Payment> payments) {
        var file = new StringBuilder(HEADER);
        for (var payment : payments) {
            file.append(String.join(",", payment.providerRef(), payment.reference(), payment.direction().name(),
                    Long.toString(payment.amount()), "VND", payment.status().name(),
                    payment.completedAt().toString())).append('\n');
        }
        return file.toString();
    }

}
