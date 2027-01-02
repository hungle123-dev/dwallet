package com.dwallet.transaction.infrastructure.adapter.client;

import com.dwallet.transaction.application.exception.ServiceUnavailableException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

class UserServiceClientTest {

    private final RestClient restClient = mock(RestClient.class);

    private final CircuitBreaker circuitBreaker = CircuitBreaker.ofDefaults("user-service");

    private final UserServiceClient client = new UserServiceClient(restClient, circuitBreaker);

    @Test
    void shouldNotRetryLookupWhileCircuitIsOpen() {
        circuitBreaker.transitionToOpenState();

        assertThrows(ServiceUnavailableException.class, () -> client.findByPhoneNumber("+84900000001"));

        assertEquals(1, circuitBreaker.getMetrics().getNumberOfNotPermittedCalls());
        verifyNoInteractions(restClient);
    }

}
