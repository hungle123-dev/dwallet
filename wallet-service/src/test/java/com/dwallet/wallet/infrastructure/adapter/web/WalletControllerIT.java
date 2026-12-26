package com.dwallet.wallet.infrastructure.adapter.web;

import com.dwallet.wallet.AbstractIT;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static io.restassured.RestAssured.given;
import static io.restassured.RestAssured.when;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.startsWith;

class WalletControllerIT extends AbstractIT {

    @Test
    void shouldGetMyWallet() {
        //given wallet
        var wallet = walletWithBalance(150_000);

        //when owner asks for it, then it is returned
        givenUser(wallet.getOwnerId())
                .when()
                .get("/api/v1/wallets/me")
                .then()
                .statusCode(200)
                .body("id", equalTo(wallet.getId().toString()))
                .body("status", equalTo("ACTIVE"))
                .body("balance.amount", equalTo(150_000))
                .body("balance.currency", equalTo("VND"));
    }

    @Test
    void shouldNotFindWalletThatIsNotOpenedYet() {
        givenUser(UUID.randomUUID())
                .when()
                .get("/api/v1/wallets/me")
                .then()
                .statusCode(404)
                .body("code", equalTo("RESOURCE_NOT_FOUND"));
    }

    @Test
    void shouldRequireToken() {
        when()
                .get("/api/v1/wallets/me")
                .then()
                .statusCode(401)
                .header("WWW-Authenticate", startsWith("Bearer"))
                .body("code", equalTo("UNAUTHENTICATED"));
    }

    @Test
    void shouldRejectTokenWithoutUserId() {
        given()
                .auth().oauth2("USER.not-a-user-id")
                .when()
                .get("/api/v1/wallets/me")
                .then()
                .statusCode(401)
                .body("code", equalTo("UNAUTHENTICATED"));
    }

    @Test
    void shouldNotBlameTokenWhenKeycloakIsDown() {
        given()
                .auth().oauth2(TOKEN_WHEN_KEYCLOAK_IS_DOWN)
                .when()
                .get("/api/v1/wallets/me")
                .then()
                .statusCode(503)
                .body("code", equalTo("DEPENDENCY_UNAVAILABLE"));
    }

    @Test
    void shouldNotFindUnknownPath() {
        givenUser(UUID.randomUUID())
                .when()
                .get("/api/v1/unknown")
                .then()
                .statusCode(404)
                .body("code", equalTo("RESOURCE_NOT_FOUND"));
    }

    @Test
    void shouldNotSupportOtherMethods() {
        givenUser(UUID.randomUUID())
                .when()
                .delete("/api/v1/wallets/me")
                .then()
                .statusCode(405)
                .body("code", equalTo("REQUEST_NOT_SUPPORTED"));
    }

    @Test
    void shouldBeReadyWhenDatabaseIsUp() {
        when()
                .get("/actuator/health/readiness")
                .then()
                .statusCode(200)
                .body("status", equalTo("UP"));
    }

    @Test
    void shouldNotListInternalApiInDocumentation() {
        when()
                .get("/v3/api-docs")
                .then()
                .statusCode(200)
                .body("paths", hasKey("/api/v1/wallets/me"))
                .body("paths", not(hasKey("/internal/postings")));
    }

}
