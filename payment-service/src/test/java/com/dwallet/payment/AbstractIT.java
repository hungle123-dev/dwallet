package com.dwallet.payment;

import com.dwallet.payment.application.domain.service.PaymentService;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.restassured.RestAssured;
import io.restassured.response.ValidatableResponse;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static java.nio.charset.StandardCharsets.UTF_8;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;

//database và Kafka thật; cổng thanh toán được giả bằng WireMock
@SpringBootTest(webEnvironment = RANDOM_PORT)
public abstract class AbstractIT {

    protected static final String WEBHOOK_PATH = "/api/v1/payments/webhooks/simulator";

    protected static final String API_KEY = "api-key-of-the-tests-only-012345";

    protected static final int THREADS = 8;

    private static final String WEBHOOK_SECRET = "webhook-secret-of-the-tests-only";

    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17.12-alpine");

    protected static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka:4.4.0");

    protected static final WireMockServer SIMULATOR = new WireMockServer(options().dynamicPort());

    static {
        POSTGRES.start();
        KAFKA.start();
        SIMULATOR.start();
    }

    //mỗi test một giao dịch, vì database dùng chung
    protected final UUID transactionId = UUID.randomUUID();

    protected final String sessionId = "sess_" + transactionId;

    protected final String providerRef = "SIM-" + transactionId;

    @LocalServerPort
    private int port;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    @Autowired
    private CircuitBreaker circuitBreaker;

    @Autowired
    protected PaymentService paymentService;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("PAYMENT_DB_URL", POSTGRES::getJdbcUrl);
        registry.add("PAYMENT_DB_USER", POSTGRES::getUsername);
        registry.add("PAYMENT_DB_PASSWORD", POSTGRES::getPassword);
        registry.add("KAFKA_BOOTSTRAP_SERVERS", KAFKA::getBootstrapServers);
        registry.add("KEYCLOAK_ISSUER_URI", () -> "http://localhost/realms/test");
        registry.add("KEYCLOAK_JWKS_URI", () -> "http://localhost/realms/test/certs");
        registry.add("SIMULATOR_URL", SIMULATOR::baseUrl);
        registry.add("SIMULATOR_API_KEY", () -> API_KEY);
        registry.add("WEBHOOK_SECRET", () -> WEBHOOK_SECRET);
        //test song song xếp hàng chờ khóa, máy CI chậm thì 1 giây không đủ; lâu quá thì test chờ khóa phải đợi theo
        registry.add("spring.datasource.hikari.connection-timeout", () -> 30_000);
        registry.add("spring.datasource.hikari.connection-init-sql", () -> "SET lock_timeout = '5s'");
    }

    @BeforeEach
    void setUp() {
        RestAssured.port = this.port;
        SIMULATOR.resetAll();
        //lỗi giả của test trước không được làm test sau bị chặn
        circuitBreaker.reset();
        simulatorOpens(okJson(session()));

        //token trong test chính là role
        when(jwtDecoder.decode(anyString())).thenAnswer(invocation -> Jwt
                .withTokenValue(invocation.getArgument(0))
                .header("alg", "none")
                .subject(UUID.randomUUID().toString())
                .claim("realm_access", Map.of("roles", List.of(invocation.<String>getArgument(0))))
                .build());
    }

    protected void simulatorOpens(ResponseDefinitionBuilder response) {
        SIMULATOR.stubFor(post(urlEqualTo("/api/v1/checkout-sessions"))
                .withRequestBody(matchingJsonPath("$.reference", equalTo(transactionId.toString())))
                .willReturn(response));
    }

    protected String session() {
        return """
                {"id":"%s","reference":"%s","providerRef":"%s","direction":"PAYIN","status":"PENDING",
                 "amount":{"amount":500000,"currency":"VND"},"checkoutUrl":"%s","createdAt":"2026-12-22T08:00:00Z"}
                """.formatted(sessionId, transactionId, providerRef, checkoutUrl());
    }

    protected String checkoutUrl() {
        return "http://localhost:8090/checkout/" + sessionId;
    }

    protected Instant nextCheckAt() {
        var time = jdbcTemplate.queryForObject("SELECT next_check_at FROM payments WHERE transaction_id = ?",
                Timestamp.class, transactionId);
        return time == null ? null : time.toInstant();
    }

    protected ValidatableResponse openCheckout(Object amount) {
        return RestAssured.given().auth().oauth2("INTERNAL_SERVICE")
                .contentType("application/json")
                .body(Map.of("transactionId", transactionId, "amount", Map.of("amount", amount, "currency", "VND")))
                .post("/internal/payments")
                .then();
    }

    protected String webhook(String eventId, String type, long amount) {
        return """
                {"eventId":"%s","type":"%s","sessionId":"%s","providerRef":"%s","amount":%d,"currency":"VND",\
                "completedAt":"2026-12-22T08:29:58Z"%s}""".formatted(eventId, type, sessionId, providerRef, amount,
                type.equals("payment.failed") ? ",\"failureReason\":\"PAYMENT_DECLINED\"" : "");
    }

    protected ValidatableResponse deliver(String body) {
        return deliver(body, sign(body, Instant.now()));
    }

    protected ValidatableResponse deliver(String body, String signature) {
        return RestAssured.given()
                .contentType("application/json")
                .header("X-Signature", signature)
                .body(body)
                .post(WEBHOOK_PATH)
                .then();
    }

    protected String sign(String body, Instant sentAt) {
        try {
            var timestamp = sentAt.getEpochSecond();
            var mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(WEBHOOK_SECRET.getBytes(UTF_8), "HmacSHA256"));
            return "t=" + timestamp + ",v1="
                    + HexFormat.of().formatHex(mac.doFinal((timestamp + "." + body).getBytes(UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    protected <T> List<T> runTogether(Callable<T> task) throws Exception {
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var start = new CyclicBarrier(THREADS);
            var futures = new ArrayList<Future<T>>();
            for (int i = 0; i < THREADS; i++) {
                futures.add(executor.submit(() -> {
                    start.await();
                    return task.call();
                }));
            }
            var results = new ArrayList<T>();
            for (var future : futures) {
                results.add(future.get(30, SECONDS));
            }
            return results;
        }
    }

    protected String status() {
        return jdbcTemplate.queryForObject(
                "SELECT status FROM payments WHERE transaction_id = ?", String.class, transactionId);
    }

    protected List<String> events() {
        return jdbcTemplate.queryForList(
                "SELECT event_type FROM outbox WHERE aggregate_id = ? ORDER BY seq", String.class, transactionId);
    }

}
