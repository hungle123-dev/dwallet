package com.dwallet.simulator.infrastructure.adapter.web;

import com.dwallet.simulator.application.domain.model.Payment;
import com.dwallet.simulator.application.port.PaymentWebPort;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.server.ResponseStatusException;

import java.text.NumberFormat;
import java.util.Locale;
import java.util.Optional;

import static org.springframework.http.HttpStatus.NOT_FOUND;

//trang HTML cho người dùng, không thuộc api.yaml
@Controller
@AllArgsConstructor
public class CheckoutController {

    private static final Locale VIETNAMESE = Locale.of("vi", "VN");

    private final PaymentWebPort port;

    @GetMapping("/checkout/{id}")
    public String show(@PathVariable String id, Model model) {
        var payment = require(port.readCheckout(id));
        model.addAttribute("payment", payment);
        model.addAttribute("amount", NumberFormat.getIntegerInstance(VIETNAMESE).format(payment.amount()) + " ₫");
        return "checkout";
    }

    @PostMapping("/checkout/{id}/pay")
    public String pay(@PathVariable String id) {
        return finish(id, true);
    }

    @PostMapping("/checkout/{id}/fail")
    public String fail(@PathVariable String id) {
        return finish(id, false);
    }

    //chuyển về trang xem, để tải lại trang không gửi form lần nữa
    private String finish(String id, boolean paid) {
        return "redirect:/checkout/" + require(port.finishCheckout(id, paid)).id();
    }

    private Payment require(Optional<Payment> payment) {
        return payment.orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Checkout session not found"));
    }

}
