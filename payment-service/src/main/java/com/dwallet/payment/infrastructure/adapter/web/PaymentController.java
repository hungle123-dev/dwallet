package com.dwallet.payment.infrastructure.adapter.web;

import com.dwallet.payment.api.PaymentsApi;
import com.dwallet.payment.api.model.CheckoutDTO;
import com.dwallet.payment.api.model.CheckoutRequestDTO;
import lombok.AllArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

@RestController
@AllArgsConstructor
public class PaymentController implements PaymentsApi {

    private final PaymentWebAdapter adapter;

    @Override
    public ResponseEntity<CheckoutDTO> openCheckout(CheckoutRequestDTO request) {
        return ResponseEntity.ok(adapter.openCheckout(request));
    }

}
