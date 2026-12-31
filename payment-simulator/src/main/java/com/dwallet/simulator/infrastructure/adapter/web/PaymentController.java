package com.dwallet.simulator.infrastructure.adapter.web;

import com.dwallet.simulator.api.PaymentsApi;
import com.dwallet.simulator.api.model.CheckoutRequestDTO;
import com.dwallet.simulator.api.model.PaymentDTO;
import com.dwallet.simulator.api.model.PayoutRequestDTO;
import lombok.AllArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;

import static org.springframework.http.HttpStatus.NOT_FOUND;

@RestController
@AllArgsConstructor
public class PaymentController implements PaymentsApi {

    private final PaymentWebAdapter adapter;

    @Override
    public ResponseEntity<PaymentDTO> openCheckout(CheckoutRequestDTO request) {
        return ResponseEntity.ok(adapter.openCheckout(request));
    }

    @Override
    public ResponseEntity<PaymentDTO> payOut(PayoutRequestDTO request) {
        return ResponseEntity.ok(adapter.payOut(request));
    }

    @Override
    public ResponseEntity<PaymentDTO> getPayment(String reference) {
        return adapter.read(reference)
                .map(ResponseEntity::ok)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Payment not found"));
    }

    @Override
    public ResponseEntity<String> getSettlement(LocalDate date) {
        return ResponseEntity.ok(adapter.readSettlement(date));
    }

}
