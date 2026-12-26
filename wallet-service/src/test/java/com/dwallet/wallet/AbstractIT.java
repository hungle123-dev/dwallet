package com.dwallet.wallet;

import com.dwallet.wallet.application.domain.model.Account;
import com.dwallet.wallet.application.domain.model.PostingResult;
import com.dwallet.wallet.application.domain.model.Topup;
import com.dwallet.wallet.application.domain.model.Transfer;
import com.dwallet.wallet.application.domain.service.PostingService;
import com.dwallet.wallet.application.domain.service.WalletService;
import io.restassured.RestAssured;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.mockito.ArgumentMatchers.anyString;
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

    protected static final String TOKEN_WHEN_KEYCLOAK_IS_DOWN = "keycloak-is-down";

    @LocalServerPort
    private int port;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Autowired
    protected WalletService walletService;

    @Autowired
    protected PostingService postingService;

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("WALLET_DB_URL", POSTGRES::getJdbcUrl);
        registry.add("WALLET_DB_USER", POSTGRES::getUsername);
        registry.add("WALLET_DB_PASSWORD", POSTGRES::getPassword);
        registry.add("KAFKA_BOOTSTRAP_SERVERS", KAFKA::getBootstrapServers);
        registry.add("KEYCLOAK_ISSUER_URI", () -> "http://localhost/realms/test");
        registry.add("KEYCLOAK_JWKS_URI", () -> "http://localhost/realms/test/certs");
        //concurrency tests queue far more requests than the pool has connections
        registry.add("spring.datasource.hikari.connection-timeout", () -> 30_000);
    }

    @BeforeEach
    void setUp() {
        RestAssured.port = this.port;

        //token in tests has the form "<role>.<user id>"
        when(jwtDecoder.decode(anyString())).thenAnswer(invocation -> {
            String token = invocation.getArgument(0);
            if (token.equals(TOKEN_WHEN_KEYCLOAK_IS_DOWN)) {
                throw new JwtException("Couldn't retrieve keys");
            }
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

    protected RequestSpecification givenInternalService() {
        return RestAssured.given().auth().oauth2("INTERNAL_SERVICE." + UUID.randomUUID())
                .contentType("application/json");
    }

    protected Account walletWithBalance(long balance) {
        var ownerId = UUID.randomUUID();
        var wallet = walletService.open(ownerId);
        if (balance == 0) {
            return wallet;
        }
        postingService.topup(new Topup(UUID.randomUUID(), ownerId, balance, null));
        return walletService.read(ownerId).orElseThrow();
    }

    protected PostingResult transfer(UUID referenceId, Account sender, Account receiver, long amount) {
        return postingService.transfer(
                new Transfer(referenceId, sender.getOwnerId(), receiver.getOwnerId(), amount, null));
    }

    protected long balanceOf(Account wallet) {
        return walletService.read(wallet.getOwnerId()).orElseThrow().getBalance();
    }

    protected int recordedPostings(UUID referenceId) {
        return jdbcTemplate.queryForObject(
                "SELECT count(*) FROM ledger_transactions WHERE reference_id = ?", Integer.class, referenceId);
    }

    protected void lockWallet(Account wallet) {
        jdbcTemplate.update("UPDATE accounts SET status = 'LOCKED' WHERE id = ?", wallet.getId());
    }

    //each outcome is the result of the task, or the exception if it was rejected
    protected List<Object> runTogether(List<? extends Callable<?>> tasks) throws Exception {
        var start = new CountDownLatch(1);
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var futures = tasks.stream().map(task -> executor.submit(() -> {
                start.await();
                return (Object) task.call();
            })).toList();
            start.countDown();

            var outcomes = new ArrayList<>();
            for (var future : futures) {
                try {
                    outcomes.add(future.get(30, SECONDS));
                } catch (ExecutionException e) {
                    outcomes.add(e.getCause());
                }
            }
            return outcomes;
        }
    }

}
