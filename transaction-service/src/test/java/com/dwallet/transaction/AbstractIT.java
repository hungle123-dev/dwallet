package com.dwallet.transaction;

import com.github.tomakehurst.wiremock.WireMockServer;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.restassured.RestAssured;
import io.restassured.specification.RequestSpecification;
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

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;

//database và Kafka thật; user-service, wallet-service và Keycloak được giả bằng WireMock
@SpringBootTest(webEnvironment = RANDOM_PORT)
public abstract class AbstractIT {

    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17.12-alpine");

    protected static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka:4.4.0");

    protected static final WireMockServer SERVICES = new WireMockServer(options().dynamicPort());

    static {
        POSTGRES.start();
        KAFKA.start();
        SERVICES.start();
    }

    @LocalServerPort
    private int port;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    @Autowired
    private List<CircuitBreaker> circuitBreakers;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("TRANSACTION_DB_URL", POSTGRES::getJdbcUrl);
        registry.add("TRANSACTION_DB_USER", POSTGRES::getUsername);
        registry.add("TRANSACTION_DB_PASSWORD", POSTGRES::getPassword);
        registry.add("KAFKA_BOOTSTRAP_SERVERS", KAFKA::getBootstrapServers);
        registry.add("KEYCLOAK_ISSUER_URI", () -> "http://localhost/realms/test");
        registry.add("KEYCLOAK_JWKS_URI", () -> "http://localhost/realms/test/certs");
        registry.add("KEYCLOAK_TOKEN_URI", () -> SERVICES.baseUrl() + "/token");
        registry.add("TRANSACTION_SERVICE_CLIENT_SECRET", () -> "test-only");
        registry.add("USER_SERVICE_URL", SERVICES::baseUrl);
        registry.add("WALLET_SERVICE_URL", SERVICES::baseUrl);
        //test song song xếp hàng chờ khóa, máy CI chậm thì 1 giây không đủ
        registry.add("spring.datasource.hikari.connection-timeout", () -> 30_000);
    }

    @BeforeEach
    void setUp() {
        RestAssured.port = this.port;
        SERVICES.resetAll();
        //lỗi giả của test trước không được làm test sau bị chặn
        circuitBreakers.forEach(CircuitBreaker::reset);
        SERVICES.stubFor(post(urlEqualTo("/token")).willReturn(okJson(
                "{\"access_token\":\"service-token\",\"token_type\":\"Bearer\",\"expires_in\":300}")));

        //token in tests has the form "<role>.<user id>"
        when(jwtDecoder.decode(anyString())).thenAnswer(invocation -> {
            String token = invocation.getArgument(0);
            var parts = token.split("\\.");
            return Jwt.withTokenValue(token)
                    .header("alg", "none")
                    .subject(parts[1])
                    .claim("realm_access", Map.of("roles", List.of(parts[0])))
                    .build();
        });
    }

    protected RequestSpecification givenUser(UUID userId) {
        return RestAssured.given().auth().oauth2("USER." + userId);
    }

}
