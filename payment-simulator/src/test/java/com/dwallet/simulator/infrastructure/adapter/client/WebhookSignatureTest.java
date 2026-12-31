package com.dwallet.simulator.infrastructure.adapter.client;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;

class WebhookSignatureTest {

    //expected value was computed with openssl
    @Test
    void shouldSignTimestampAndBody() {
        var signature = WebhookSignature.sign("{\"eventId\":\"evt_123\"}", Instant.ofEpochSecond(1766392200), "secret");

        assertEquals("t=1766392200,v1=360b5408a2845a7c5bdfda6556644c267926ad4866160ab86825b2c021029236", signature);
    }

}
