package com.dwallet.simulator;

import com.github.tomakehurst.wiremock.WireMockServer;
import io.restassured.RestAssured;
import io.restassured.response.ValidatableResponse;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.util.Map;
import java.util.UUID;

import static com.github.tomakehurst.wiremock.client.WireMock.ok;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;

//bên nhận webhook được giả bằng WireMock
@SpringBootTest(webEnvironment = RANDOM_PORT)
public abstract class AbstractIT {

    protected static final String WEBHOOK_SECRET = "webhook-secret-of-the-tests-only";

    protected static final WireMockServer RECEIVER = new WireMockServer(options().dynamicPort());

    private static final String API_KEY = "api-key-of-the-tests-only-012345";

    static {
        RECEIVER.start();
    }

    //mỗi test một mã, vì dữ liệu nằm chung trong bộ nhớ
    protected final String reference = UUID.randomUUID().toString();

    @LocalServerPort
    private int port;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("SIMULATOR_API_KEY", () -> API_KEY);
        registry.add("WEBHOOK_SECRET", () -> WEBHOOK_SECRET);
        registry.add("WEBHOOK_URL", () -> RECEIVER.baseUrl() + "/webhook");
    }

    @BeforeEach
    void setUp() {
        RestAssured.port = this.port;
        RECEIVER.resetAll();
        RECEIVER.stubFor(post(urlEqualTo("/webhook")).willReturn(ok()));
    }

    protected RequestSpecification givenCaller() {
        return RestAssured.given().header("X-Api-Key", API_KEY).contentType("application/json");
    }

    protected ValidatableResponse openCheckout(String reference, Object amount) {
        return givenCaller()
                .body(Map.of("reference", reference, "amount", money(amount)))
                .post("/api/v1/checkout-sessions")
                .then();
    }

    protected ValidatableResponse payOut(String reference, Object amount) {
        return givenCaller()
                .body(Map.of("reference", reference, "amount", money(amount), "bankAccount", Map.of(
                        "bankCode", "VCB", "accountNumber", "0123456789", "accountName", "NGUYEN VAN A")))
                .post("/api/v1/payouts")
                .then();
    }

    protected ValidatableResponse press(String button, String checkoutId) {
        return RestAssured.given().redirects().follow(false).post("/checkout/{id}/" + button, checkoutId).then();
    }

    private Map<String, Object> money(Object amount) {
        return Map.of("amount", amount, "currency", "VND");
    }

}
