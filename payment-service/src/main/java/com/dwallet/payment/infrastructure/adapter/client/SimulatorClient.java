package com.dwallet.payment.infrastructure.adapter.client;

import com.dwallet.payment.application.domain.model.CheckoutSession;
import com.dwallet.payment.application.domain.model.Currency;
import com.dwallet.payment.application.domain.model.Payment;
import com.dwallet.payment.application.domain.model.PaymentResult;
import com.dwallet.payment.application.exception.ProviderUnavailableException;
import com.dwallet.payment.application.port.PaymentProviderPort;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

//tên trường và trạng thái của cổng thanh toán chỉ được biết ở đây và ở nơi nhận webhook
@Slf4j
@Component
@AllArgsConstructor
public class SimulatorClient implements PaymentProviderPort {

    private final RestClient simulatorRestClient;

    private final CircuitBreaker simulatorCircuitBreaker;

    //id giao dịch là mã của khoản thu bên cổng: gửi lại cùng mã thì không mở phiên thứ hai
    @Override
    public CheckoutSession openCheckout(Payment payment) {
        return call(() -> {
            var response = simulatorRestClient.post()
                    .uri("/api/v1/checkout-sessions")
                    .body(Map.of(
                            "reference", payment.getTransactionId(),
                            "amount", Map.of("amount", payment.getAmount(), "currency", payment.getCurrency())))
                    .retrieve()
                    .requiredBody(JsonNode.class);
            return new CheckoutSession(
                    text(response, "id"), text(response, "providerRef"), text(response, "checkoutUrl"));
        });
    }

    @Override
    public Optional<PaymentResult> findResult(Payment payment) {
        return call(() -> {
            try {
                return toResult(simulatorRestClient.get()
                        .uri("/api/v1/payments/{reference}", payment.getTransactionId())
                        .retrieve()
                        .requiredBody(JsonNode.class));
            } catch (HttpClientErrorException.NotFound e) {
                //cổng giả lập khởi động lại là quên hết
                log.warn("Payment provider does not know payment {}", payment.getId());
                return Optional.empty();
            }
        });
    }

    private Optional<PaymentResult> toResult(JsonNode response) {
        var status = text(response, "status");
        return switch (status) {
            case "PENDING" -> Optional.empty();
            case "SUCCEEDED", "FAILED" -> Optional.of(new PaymentResult(
                    status.equals("SUCCEEDED"),
                    response.required("amount").required("amount").longValue(),
                    Currency.valueOf(text(response.required("amount"), "currency")),
                    response.path("failureReason").asString(null),
                    Instant.parse(text(response, "completedAt"))));
            default -> throw new IllegalStateException("Unknown payment status " + status);
        };
    }

    private String text(JsonNode node, String field) {
        return node.required(field).stringValue();
    }

    //mọi thứ không phải câu trả lời rõ ràng đều là "chưa biết kết quả"
    private <T> T call(Supplier<T> request) {
        try {
            return simulatorCircuitBreaker.executeSupplier(request);
        } catch (RuntimeException e) {
            throw new ProviderUnavailableException(e);
        }
    }

}
