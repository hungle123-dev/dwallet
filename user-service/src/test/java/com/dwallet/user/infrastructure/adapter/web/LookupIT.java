package com.dwallet.user.infrastructure.adapter.web;

import com.dwallet.user.AbstractIT;
import com.dwallet.user.application.domain.model.NewUser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Map;
import java.util.UUID;

import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.not;

class LookupIT extends AbstractIT {

    @Test
    void shouldShowOnlyMaskedNameToUsers() {
        var recipient = onboardedUser();

        givenToken("USER", newUser())
                .queryParam("phone", recipient.phoneNumber())
                .get("/api/v1/users/lookup")
                .then()
                .statusCode(200)
                .body("maskedName", equalTo("Alice N***"))
                .body("$", not(hasKey("id")))
                .body("$", not(hasKey("kycStatus")));
    }

    @Test
    void shouldGiveServicesTheUserId() {
        var user = onboardedUser();

        givenToken("INTERNAL_SERVICE", UUID.randomUUID(), Map.of())
                .queryParam("phone", user.phoneNumber())
                .get("/internal/users")
                .then()
                .statusCode(200)
                .body("id", equalTo(user.id().toString()))
                .body("email", equalTo(user.email()))
                .body("maskedName", equalTo("Alice N***"));
    }

    @Test
    void shouldNotFindUnknownPhoneNumber() {
        givenToken("USER", newUser())
                .queryParam("phone", newUser().phoneNumber())
                .get("/api/v1/users/lookup")
                .then()
                .statusCode(404)
                .body("code", equalTo("RESOURCE_NOT_FOUND"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "0900000001", "+8490000000", "+84900000001 or 1=1"})
    void shouldRejectMalformedPhoneNumber(String phone) {
        givenToken("USER", newUser())
                .queryParam("phone", phone)
                .get("/api/v1/users/lookup")
                .then()
                .statusCode(400)
                .body("code", equalTo("VALIDATION_ERROR"));
    }

    @Test
    void shouldNotLetUsersCallInternalLookup() {
        givenToken("USER", newUser())
                .queryParam("phone", "+84900000001")
                .get("/internal/users")
                .then()
                .statusCode(403);
    }

    private NewUser onboardedUser() {
        var user = newUser();
        userService.onboard(user);
        return user;
    }

}
