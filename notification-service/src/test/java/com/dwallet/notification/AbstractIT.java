package com.dwallet.notification;

import io.restassured.RestAssured;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.List;

import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;

//database, Kafka và máy chủ email đều thật
@SpringBootTest(webEnvironment = RANDOM_PORT)
public abstract class AbstractIT {

    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17.12-alpine");

    protected static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka:4.4.0");

    private static final GenericContainer<?> MAILPIT = new GenericContainer<>("axllent/mailpit:v1.35.1")
            .withExposedPorts(1025, 8025)
            .waitingFor(Wait.forHttp("/readyz").forPort(8025));

    static {
        POSTGRES.start();
        KAFKA.start();
        MAILPIT.start();
    }

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("NOTIFICATION_DB_URL", POSTGRES::getJdbcUrl);
        registry.add("NOTIFICATION_DB_USER", POSTGRES::getUsername);
        registry.add("NOTIFICATION_DB_PASSWORD", POSTGRES::getPassword);
        registry.add("KAFKA_BOOTSTRAP_SERVERS", KAFKA::getBootstrapServers);
        registry.add("SMTP_HOST", MAILPIT::getHost);
        registry.add("SMTP_PORT", () -> MAILPIT.getMappedPort(1025));
        registry.add("dwallet.retry.first-delay", () -> 1_000);
        registry.add("dwallet.retry.max-delay", () -> 2_000);
        registry.add("KEYCLOAK_ISSUER_URI", () -> "http://localhost/realms/test");
        registry.add("KEYCLOAK_JWKS_URI", () -> "http://localhost/realms/test/certs");
    }

    //nội dung các email có chứa đoạn này, mới nhất trước
    protected List<Email> emailsContaining(String text) {
        List<String> ids = RestAssured.given()
                .queryParam("query", "\"" + text + "\"")
                .get(mailpit("/api/v1/search"))
                .then().statusCode(200).extract().path("messages.ID");
        return ids.stream().map(id -> {
            var message = RestAssured.get(mailpit("/api/v1/message/" + id)).then().statusCode(200).extract();
            return new Email(message.path("To[0].Address"), message.path("Subject"), message.path("HTML"));
        }).toList();
    }

    private String mailpit(String path) {
        return "http://" + MAILPIT.getHost() + ":" + MAILPIT.getMappedPort(8025) + path;
    }

    protected record Email(String to, String subject, String html) {
    }

}
