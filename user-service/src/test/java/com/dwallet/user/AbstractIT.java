package com.dwallet.user;

import com.dwallet.user.application.domain.model.NewUser;
import com.dwallet.user.application.domain.service.UserService;
import io.restassured.RestAssured;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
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
import java.util.concurrent.ThreadLocalRandom;

import static org.mockito.Mockito.when;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;

@SpringBootTest(webEnvironment = RANDOM_PORT)
public abstract class AbstractIT {

    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17.12-alpine");

    protected static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka:4.4.0");

    static {
        POSTGRES.start();
        KAFKA.start();
    }

    @LocalServerPort
    private int port;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Autowired
    protected UserService userService;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("USER_DB_URL", POSTGRES::getJdbcUrl);
        registry.add("USER_DB_USER", POSTGRES::getUsername);
        registry.add("USER_DB_PASSWORD", POSTGRES::getPassword);
        //test song song xếp hàng chờ khóa, máy CI chậm thì 1 giây không đủ
        registry.add("spring.datasource.hikari.connection-timeout", () -> 30_000);
        registry.add("spring.datasource.hikari.connection-init-sql", () -> "SET lock_timeout = '30s'");
        registry.add("KYC_ENCRYPTION_KEY", () -> "0f".repeat(32));
        registry.add("KYC_HASH_KEY", () -> "hash-key-of-tests".repeat(2));
        registry.add("KAFKA_BOOTSTRAP_SERVERS", KAFKA::getBootstrapServers);
        registry.add("KEYCLOAK_ISSUER_URI", () -> "http://localhost/realms/test");
        registry.add("KEYCLOAK_JWKS_URI", () -> "http://localhost/realms/test/certs");
    }

    @BeforeEach
    void setUp() {
        RestAssured.port = this.port;
    }

    protected RequestSpecification givenToken(String role, NewUser user) {
        return givenToken(role, user.id(), Map.of(
                "email", user.email(), "phone_number", user.phoneNumber(), "name", user.fullName()));
    }

    protected RequestSpecification givenToken(String role, UUID userId, Map<String, Object> claims) {
        var token = "token-of-" + userId;
        when(jwtDecoder.decode(token)).thenReturn(Jwt.withTokenValue(token)
                .header("alg", "none")
                .subject(userId.toString())
                .claim("realm_access", Map.of("roles", List.of(role)))
                .claims(all -> all.putAll(claims))
                .build());
        return RestAssured.given().auth().oauth2(token);
    }

    protected NewUser newUser() {
        var id = UUID.randomUUID();
        return new NewUser(id, id + "@example.com", randomPhoneNumber(), "Alice Nguyen");
    }

    private String randomPhoneNumber() {
        return "+84" + ThreadLocalRandom.current().nextInt(100_000_000, 1_000_000_000);
    }

}
