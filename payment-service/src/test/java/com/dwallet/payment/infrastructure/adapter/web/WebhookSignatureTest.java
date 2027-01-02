package com.dwallet.payment.infrastructure.adapter.web;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WebhookSignatureTest {

    //ví dụ trong API Specification §4.6
    private static final String SECRET = "example-webhook-secret";

    private static final Instant SENT_AT = Instant.ofEpochSecond(1_797_928_200);

    private static final String SIGNATURE =
            "t=1797928200,v1=3154b4714185af07b8049dffb065662dba58b1445b129c0ee0680e2d6ef75811";

    private static final String BODY = "{\"eventId\":\"evt_123\",\"type\":\"payment.succeeded\","
            + "\"sessionId\":\"sess_9f8e7d\",\"providerRef\":\"SIM-20261222-1b9c04f7a2e5\",\"amount\":500000,"
            + "\"currency\":\"VND\",\"completedAt\":\"2026-12-22T08:29:58Z\"}";

    @ParameterizedTest
    @CsvSource({
            "-301, false",
            "-300, true",
            "0, true",
            "300, true",
            "301, false"
    })
    void shouldOnlyAcceptRecentSignature(long secondsLater, boolean valid) {
        assertEquals(valid, WebhookSignature.isValid(SIGNATURE, BODY, SENT_AT.plusSeconds(secondsLater), SECRET));
    }

    @Test
    void shouldRejectChangedBodyTimeOrSecret() {
        assertTrue(WebhookSignature.isValid(SIGNATURE, BODY, SENT_AT, SECRET));
        assertFalse(WebhookSignature.isValid(SIGNATURE, BODY.replace("500000", "900000"), SENT_AT, SECRET));
        assertFalse(WebhookSignature.isValid(SIGNATURE.replace("8200", "8201"), BODY, SENT_AT, SECRET));
        assertFalse(WebhookSignature.isValid(SIGNATURE, BODY, SENT_AT, "another-secret"));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {
            "",
            "t=1797928200",
            "v1=3154b4714185af07b8049dffb065662dba58b1445b129c0ee0680e2d6ef75811",
            "t=1797928200,v1=",
            "t=99999999999999999999,v1=3154b4714185af07b8049dffb065662dba58b1445b129c0ee0680e2d6ef75811",
            "t=-1,v1=3154b4714185af07b8049dffb065662dba58b1445b129c0ee0680e2d6ef75811"
    })
    void shouldRejectMalformedSignature(String signature) {
        assertFalse(WebhookSignature.isValid(signature, BODY, SENT_AT, SECRET));
    }

}
