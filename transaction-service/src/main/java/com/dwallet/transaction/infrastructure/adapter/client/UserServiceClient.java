package com.dwallet.transaction.infrastructure.adapter.client;

import com.dwallet.common.exception.ErrorType;
import com.dwallet.transaction.application.domain.model.Party;
import com.dwallet.transaction.application.domain.service.Backoff;
import com.dwallet.transaction.application.exception.ServiceUnavailableException;
import com.dwallet.transaction.application.exception.UserServiceRejectedException;
import com.dwallet.transaction.application.port.UserServicePort;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import java.util.LinkedHashMap;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

@Component
public class UserServiceClient implements UserServicePort {

    private static final String SERVICE = "user-service";

    //tra người nhận chỉ đọc nên gọi lại được
    private static final int LOOKUP_ATTEMPTS = 3;

    private final RestClient restClient;

    private final CircuitBreaker circuitBreaker;

    public UserServiceClient(RestClient userRestClient, CircuitBreaker userCircuitBreaker) {
        this.restClient = userRestClient;
        this.circuitBreaker = userCircuitBreaker;
    }

    @Override
    public Optional<Party> findByPhoneNumber(String phoneNumber) {
        for (int attempt = 1; attempt < LOOKUP_ATTEMPTS; attempt++) {
            try {
                return lookUp(phoneNumber);
            } catch (ServiceUnavailableException e) {
                Backoff.pause(attempt);
            }
        }
        return lookUp(phoneNumber);
    }

    private Optional<Party> lookUp(String phoneNumber) {
        return call(() -> restClient.get()
                .uri("/internal/users?phone={phone}", phoneNumber)
                .exchange((request, response) -> {
                    if (response.getStatusCode().value() == 404) {
                        return Optional.empty();
                    }
                    requireSuccess(response.getStatusCode());
                    return Optional.of(toParty(response.bodyTo(JsonNode.class)));
                }));
    }

    //không tự gửi lại: mỗi lần sai PIN đều bị đếm, và mã xác thực khuôn mặt chỉ dùng được một lần
    @Override
    public Party verifyPin(UUID userId, String pin, String faceCheckToken) {
        var body = new LinkedHashMap<String, Object>();
        body.put("pin", pin);
        if (faceCheckToken != null) {
            body.put("faceCheckToken", faceCheckToken);
        }
        return call(() -> restClient.post()
                .uri("/internal/users/{id}/pin/verify", userId)
                .body(body)
                .exchange((request, response) -> {
                    var status = response.getStatusCode();
                    var type = switch (status.value()) {
                        case 404 -> ErrorType.NOT_FOUND;
                        case 422 -> ErrorType.REJECTED;
                        case 423 -> ErrorType.LOCKED;
                        default -> null;
                    };
                    if (type != null) {
                        throw rejected(type, response.bodyTo(JsonNode.class));
                    }
                    requireSuccess(status);
                    return toParty(response.bodyTo(JsonNode.class));
                }));
    }

    //mọi thứ không phải câu trả lời rõ ràng đều là "chưa dùng được", gửi lại sau
    private <T> T call(Supplier<T> request) {
        try {
            return circuitBreaker.executeSupplier(request);
        } catch (UserServiceRejectedException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new ServiceUnavailableException(SERVICE, e);
        }
    }

    private void requireSuccess(HttpStatusCode status) {
        if (!status.is2xxSuccessful()) {
            throw new IllegalStateException("Status " + status.value());
        }
    }

    private UserServiceRejectedException rejected(ErrorType type, JsonNode problem) {
        var properties = new LinkedHashMap<String, Object>();
        if (problem.has("remainingAttempts")) {
            properties.put("remainingAttempts", problem.get("remainingAttempts").asInt());
        }
        if (problem.has("lockedUntil")) {
            properties.put("lockedUntil", problem.get("lockedUntil").asString());
        }
        return new UserServiceRejectedException(
                type, problem.get("code").asString(), problem.get("detail").asString(), properties);
    }

    private Party toParty(JsonNode user) {
        return new Party(UUID.fromString(user.get("id").asString()),
                user.get("maskedName").asString(),
                //thiếu email thì chỉ không có thông báo, tiền vẫn chuyển được
                user.path("email").asString(null),
                user.get("kycStatus").asString());
    }

}
