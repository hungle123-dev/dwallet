package com.dwallet.gateway;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.restassured.RestAssured;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;

import static org.hamcrest.Matchers.equalTo;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;

@SpringBootTest(webEnvironment = RANDOM_PORT)
class ApplicationIT {

    private static HttpServer userService;

    private static HttpServer walletService;

    private static HttpServer transactionService;

    private static HttpServer paymentService;

    @LocalServerPort
    private int port;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @BeforeAll
    static void startServices() throws IOException {
        userService = startService("user-service");
        walletService = startService("wallet-service");
        transactionService = startService("transaction-service");
        paymentService = startService("payment-service");
    }

    @AfterAll
    static void stopServices() {
        userService.stop(0);
        walletService.stop(0);
        transactionService.stop(0);
        paymentService.stop(0);
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("USER_SERVICE_URL", () -> urlOf(userService));
        registry.add("WALLET_SERVICE_URL", () -> urlOf(walletService));
        registry.add("TRANSACTION_SERVICE_URL", () -> urlOf(transactionService));
        registry.add("PAYMENT_SERVICE_URL", () -> urlOf(paymentService));
        registry.add("KEYCLOAK_ISSUER_URI", () -> "http://localhost/realms/test");
        registry.add("KEYCLOAK_JWKS_URI", () -> "http://localhost/realms/test/certs");
    }

    @BeforeEach
    void setUp() {
        RestAssured.port = this.port;

        //token in tests is the role
        when(jwtDecoder.decode(anyString())).thenAnswer(invocation -> Jwt
                .withTokenValue(invocation.getArgument(0))
                .header("alg", "none")
                .subject("user")
                .claim("realm_access", Map.of("roles", List.of(invocation.<String>getArgument(0))))
                .build());
    }

    @ParameterizedTest
    @CsvSource({
            "/api/v1/users/me, user-service",
            "/api/v1/wallets/me, wallet-service",
            "/api/v1/transfers, transaction-service",
            "/api/v1/transactions, transaction-service"
    })
    void shouldForwardRequestWithToken(String path, String service) {
        givenToken("USER")
                .get(path)
                .then()
                .statusCode(200)
                .body("service", equalTo(service))
                .body("path", equalTo(path))
                .body("authorization", equalTo("Bearer USER"));
    }

    @Test
    void shouldRequireToken() {
        RestAssured
                .get("/api/v1/users/me")
                .then()
                .statusCode(401)
                .body("code", equalTo("UNAUTHENTICATED"));
    }

    //cổng thanh toán không có token, payment-service tự kiểm chữ ký
    @Test
    void shouldForwardWebhookWithoutToken() {
        RestAssured
                .post("/api/v1/payments/webhooks/simulator")
                .then()
                .statusCode(200)
                .body("service", equalTo("payment-service"));
    }

    @Test
    void shouldRequireTokenForOtherPaymentRequests() {
        RestAssured.get("/api/v1/payments/webhooks/simulator").then().statusCode(401);
        RestAssured.post("/api/v1/payments").then().statusCode(401);
    }

    @Test
    void shouldHideInternalApi() {
        givenToken("INTERNAL_SERVICE")
                .post("/internal/postings")
                .then()
                .statusCode(404)
                .body("code", equalTo("RESOURCE_NOT_FOUND"));
    }

    @Test
    void shouldNotFindUnknownPath() {
        givenToken("USER")
                .get("/api/v1/unknown")
                .then()
                .statusCode(404)
                .body("code", equalTo("RESOURCE_NOT_FOUND"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/v1/users/crash", "/api/v1/users/slow"})
    void shouldAskToTryAgainWhenServiceDoesNotAnswer(String path) {
        givenToken("USER")
                .get(path)
                .then()
                .statusCode(503)
                .body("code", equalTo("DEPENDENCY_UNAVAILABLE"));
    }

    private RequestSpecification givenToken(String role) {
        return RestAssured.given().auth().oauth2(role);
    }

    private static HttpServer startService(String name) throws IOException {
        var server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.createContext("/", exchange -> {
            var body = """
                    { "service": "%s", "path": "%s", "authorization": "%s" }
                    """.formatted(name, exchange.getRequestURI(), exchange.getRequestHeaders().getFirst("Authorization"));
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length());
            exchange.getResponseBody().write(body.getBytes());
            exchange.close();
        });
        //closes the connection without an answer
        server.createContext("/api/v1/users/crash", HttpExchange::close);
        //accepts the request but never answers
        server.createContext("/api/v1/users/slow", exchange -> { });
        server.start();
        return server;
    }

    private static String urlOf(HttpServer server) {
        return "http://localhost:" + server.getAddress().getPort();
    }

}
