package com.dwallet.common.security;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.security.oauth2.server.resource.autoconfigure.OAuth2ResourceServerAutoConfiguration;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Kiểm phần cấu hình token trong common.yaml bằng token ký thật.
 */
class TokenValidationTest {

    private static final String ISSUER = "http://localhost/realms/dwallet";

    private static final String AUDIENCE = "dwallet-api";

    private static RSAKey keycloakKey;

    private static HttpServer keycloak;

    @BeforeAll
    static void startKeycloak() throws JOSEException, IOException {
        keycloakKey = new RSAKeyGenerator(2048).keyID("test").generate();
        var publicKeys = new JWKSet(keycloakKey).toString().getBytes();

        keycloak = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        keycloak.createContext("/certs", exchange -> {
            exchange.sendResponseHeaders(200, publicKeys.length);
            exchange.getResponseBody().write(publicKeys);
            exchange.close();
        });
        keycloak.start();
    }

    @AfterAll
    static void stopKeycloak() {
        keycloak.stop(0);
    }

    @Test
    void shouldAcceptTokenIssuedForThisApi() {
        //given valid token
        var token = token(keycloakKey, ISSUER, AUDIENCE, Instant.now());

        //when it is decoded, then it is accepted
        assertEquals("user", decode(token));
    }

    @Test
    void shouldRejectTokenForOtherApplication() {
        //given token with other audience
        var token = token(keycloakKey, ISSUER, "other-app", Instant.now());

        //when it is decoded, then it is rejected
        assertThrows(JwtException.class, () -> decode(token));
    }

    @Test
    void shouldRejectTokenFromOtherIssuer() {
        //given token from other issuer
        var token = token(keycloakKey, "http://localhost/realms/other", AUDIENCE, Instant.now());

        //when it is decoded, then it is rejected
        assertThrows(JwtException.class, () -> decode(token));
    }

    @Test
    void shouldRejectExpiredToken() {
        //given token issued yesterday
        var token = token(keycloakKey, ISSUER, AUDIENCE, Instant.now().minus(Duration.ofDays(1)));

        //when it is decoded, then it is rejected
        assertThrows(JwtException.class, () -> decode(token));
    }

    @Test
    void shouldRejectTokenSignedWithOtherKey() throws JOSEException {
        //given token signed with a key Keycloak does not have
        var otherKey = new RSAKeyGenerator(2048).keyID("test").generate();
        var token = token(otherKey, ISSUER, AUDIENCE, Instant.now());

        //when it is decoded, then it is rejected
        assertThrows(JwtException.class, () -> decode(token));
    }

    private String decode(String token) {
        var subject = new String[1];
        new WebApplicationContextRunner()
                .withInitializer(new ConfigDataApplicationContextInitializer())
                .withConfiguration(AutoConfigurations.of(OAuth2ResourceServerAutoConfiguration.class))
                .withPropertyValues(
                        "spring.config.name=common",
                        "KEYCLOAK_ISSUER_URI=" + ISSUER,
                        "KEYCLOAK_JWKS_URI=http://localhost:" + keycloak.getAddress().getPort() + "/certs")
                .run(context -> subject[0] = context.getBean(JwtDecoder.class).decode(token).getSubject());
        return subject[0];
    }

    private String token(RSAKey key, String issuer, String audience, Instant issuedAt) {
        var claims = JwtClaimsSet.builder()
                .subject("user")
                .issuer(issuer)
                .audience(List.of(audience))
                .issuedAt(issuedAt)
                .expiresAt(issuedAt.plusSeconds(300))
                .build();
        var encoder = new NimbusJwtEncoder((selector, context) -> selector.select(new JWKSet(key)));
        return encoder.encode(JwtEncoderParameters.from(claims)).getTokenValue();
    }

}
