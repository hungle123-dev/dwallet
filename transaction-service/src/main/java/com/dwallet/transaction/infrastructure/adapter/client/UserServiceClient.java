package com.dwallet.transaction.infrastructure.adapter.client;

import com.dwallet.common.exception.ErrorType;
import com.dwallet.transaction.application.domain.model.Party;
import com.dwallet.transaction.application.exception.ServiceUnavailableException;
import com.dwallet.transaction.application.exception.UserServiceRejectedException;
import com.dwallet.transaction.application.port.UserServicePort;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

@Component
public class UserServiceClient implements UserServicePort {

    private static final String SERVICE = "user-service";

    private final RestClient restClient;

    public UserServiceClient(RestClient userRestClient) {
        this.restClient = userRestClient;
    }

    @Override
    public Optional<Party> findByPhoneNumber(String phoneNumber) {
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

    //không tự gửi lại: mỗi lần sai PIN đều bị đếm
    @Override
    public Party verifyPin(UUID userId, String pin) {
        return call(() -> restClient.post()
                .uri("/internal/users/{id}/pin/verify", userId)
                .body(Map.of("pin", pin))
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
            return request.get();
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
                user.get("kycStatus").asString());
    }

}
