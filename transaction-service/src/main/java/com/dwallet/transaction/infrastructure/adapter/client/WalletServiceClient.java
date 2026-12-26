package com.dwallet.transaction.infrastructure.adapter.client;

import com.dwallet.transaction.application.domain.model.PostingOutcome;
import com.dwallet.transaction.application.domain.model.Transaction;
import com.dwallet.transaction.application.port.WalletServicePort;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

@Slf4j
@Component
public class WalletServiceClient implements WalletServicePort {

    private final RestClient restClient;

    private final CircuitBreaker circuitBreaker;

    public WalletServiceClient(RestClient walletRestClient, CircuitBreaker walletCircuitBreaker) {
        this.restClient = walletRestClient;
        this.circuitBreaker = walletCircuitBreaker;
    }

    @Override
    public boolean isAvailable() {
        return circuitBreaker.getState() != CircuitBreaker.State.OPEN;
    }

    //mã lệnh ghi sổ là id giao dịch, nên gửi lại bao nhiêu lần cũng chỉ ghi một lần
    @Override
    public PostingOutcome post(Transaction transaction) {
        if (!circuitBreaker.tryAcquirePermission()) {
            return PostingOutcome.unknown();
        }
        var start = System.nanoTime();
        var outcome = send(transaction);
        var duration = System.nanoTime() - start;
        if (outcome.result() == PostingOutcome.Result.UNKNOWN) {
            circuitBreaker.onError(duration, TimeUnit.NANOSECONDS, new IllegalStateException("No clear answer"));
        } else {
            circuitBreaker.onSuccess(duration, TimeUnit.NANOSECONDS);
        }
        return outcome;
    }

    private PostingOutcome send(Transaction transaction) {
        try {
            return restClient.post()
                    .uri("/internal/postings")
                    .body(toRequest(transaction))
                    .exchange((request, response) -> {
                        var status = response.getStatusCode();
                        if (status.is2xxSuccessful()) {
                            return PostingOutcome.posted();
                        }
                        if (status.value() == 422) {
                            return PostingOutcome.rejected(response.bodyTo(JsonNode.class).get("code").asString());
                        }
                        log.warn("Posting of transaction {} got status {}", transaction.getId(), status.value());
                        return PostingOutcome.unknown();
                    });
        } catch (RuntimeException e) {
            log.warn("Posting of transaction {} has no answer: {}", transaction.getId(), e.getMessage());
            return PostingOutcome.unknown();
        }
    }

    private Map<String, Object> toRequest(Transaction transaction) {
        var request = new LinkedHashMap<String, Object>();
        request.put("referenceId", transaction.getId());
        request.put("postingType", "TRANSFER");
        request.put("ownerId", transaction.getUserId());
        request.put("counterpartyOwnerId", transaction.getCounterpartyUserId());
        request.put("amount", Map.of("amount", transaction.getAmount(), "currency", transaction.getCurrency()));
        if (transaction.getDescription() != null) {
            request.put("description", transaction.getDescription());
        }
        return request;
    }

}
