package com.dwallet.user.infrastructure.adapter.web;

import com.dwallet.user.AbstractIT;
import com.dwallet.user.application.domain.model.NewUser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.Map;
import java.util.UUID;

import static io.restassured.RestAssured.when;
import static org.hamcrest.Matchers.equalTo;

class UserControllerIT extends AbstractIT {

    @Test
    void shouldCreateProfileFromToken() {
        //given signed-in user
        var user = newUser();

        //when user is onboarded, then profile has the data of the account
        givenToken("USER", user)
                .post("/api/v1/users/me/onboarding")
                .then()
                .statusCode(201)
                .body("id", equalTo(user.id().toString()))
                .body("email", equalTo(user.email()))
                .body("phoneNumber", equalTo(user.phoneNumber()))
                .body("fullName", equalTo("Alice Nguyen"))
                .body("kycStatus", equalTo("NONE"));

        //and it can be read
        givenToken("USER", user)
                .get("/api/v1/users/me")
                .then()
                .statusCode(200)
                .body("email", equalTo(user.email()));
    }

    @Test
    void shouldReturnExistingProfileWhenOnboardedAgain() {
        //given onboarded user
        var user = newUser();
        userService.onboard(user);

        //when user is onboarded again, then existing profile is returned
        givenToken("USER", user)
                .post("/api/v1/users/me/onboarding")
                .then()
                .statusCode(200)
                .body("id", equalTo(user.id().toString()));
    }

    @Test
    void shouldNotShareProfileBetweenUsers() {
        //given onboarded user
        userService.onboard(newUser());

        //when another user asks for own profile, then it is not found
        givenToken("USER", newUser())
                .get("/api/v1/users/me")
                .then()
                .statusCode(404)
                .body("code", equalTo("NOT_ONBOARDED"));
    }

    @Test
    void shouldRejectPhoneNumberOfAnotherUser() {
        //given onboarded user
        var user = newUser();
        userService.onboard(user);

        //when another user has the same phone number, then it is rejected
        var other = new NewUser(UUID.randomUUID(), "other-" + user.email(), user.phoneNumber(), "Bob");
        givenToken("USER", other)
                .post("/api/v1/users/me/onboarding")
                .then()
                .statusCode(409)
                .body("code", equalTo("PHONE_NUMBER_TAKEN"));
    }

    @Test
    void shouldRejectEmailOfAnotherUser() {
        //given onboarded user
        var user = newUser();
        userService.onboard(user);

        //when another user has the same email, then it is rejected
        var other = new NewUser(UUID.randomUUID(), user.email(), newUser().phoneNumber(), "Bob");
        givenToken("USER", other)
                .post("/api/v1/users/me/onboarding")
                .then()
                .statusCode(409)
                .body("code", equalTo("EMAIL_TAKEN"));
    }

    @Test
    void shouldRejectAccountWithoutPhoneNumber() {
        givenToken("USER", UUID.randomUUID(), Map.of("email", "alice@example.com"))
                .post("/api/v1/users/me/onboarding")
                .then()
                .statusCode(400)
                .body("code", equalTo("VALIDATION_ERROR"));
    }

    @Test
    void shouldRequireToken() {
        when()
                .get("/api/v1/users/me")
                .then()
                .statusCode(401)
                .body("code", equalTo("UNAUTHENTICATED"));
    }

    @ParameterizedTest
    @CsvSource({
            "USER, 403",
            "ADMIN, 404"
    })
    void shouldAllowOnlyAdminOnAdminPaths(String role, int status) {
        givenToken(role, newUser())
                .get("/api/v1/admin/unknown")
                .then()
                .statusCode(status);
    }

    @Test
    void shouldRequireUserRole() {
        givenToken("INTERNAL_SERVICE", newUser())
                .get("/api/v1/users/me")
                .then()
                .statusCode(403)
                .body("code", equalTo("ACCESS_DENIED"));
    }

}
