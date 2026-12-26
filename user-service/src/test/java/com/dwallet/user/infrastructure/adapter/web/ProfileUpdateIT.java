package com.dwallet.user.infrastructure.adapter.web;

import com.dwallet.user.AbstractIT;
import com.dwallet.user.application.domain.model.NewUser;
import io.restassured.response.Response;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.hamcrest.Matchers.equalTo;

class ProfileUpdateIT extends AbstractIT {

    private static final String PATH = "/api/v1/users/me";

    @Test
    void shouldChangeOnlyTheFieldsThatAreSent() {
        var user = onboardedUser();

        patch(user, "{\"dateOfBirth\":\"1995-04-20\"}")
                .then()
                .statusCode(200)
                .body("dateOfBirth", equalTo("1995-04-20"))
                .body("fullName", equalTo("Alice Nguyen"));

        patch(user, "{\"fullName\":\"Nguyễn Thị Lan\"}")
                .then()
                .statusCode(200)
                .body("fullName", equalTo("Nguyễn Thị Lan"))
                .body("dateOfBirth", equalTo("1995-04-20"));

        givenToken("USER", user)
                .get(PATH)
                .then()
                .body("fullName", equalTo("Nguyễn Thị Lan"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"email\":\"other@example.com\"}",
            "{\"phoneNumber\":\"+84900000009\"}",
            "{\"kycStatus\":\"VERIFIED\"}",
            "{\"fullName\":\"   \"}",
            "{\"fullName\":\"a\\u0000b\"}",
            "{\"dateOfBirth\":\"2999-01-01\"}",
            "{\"dateOfBirth\":\"yesterday\"}"
    })
    void shouldRejectChangeThatIsNotAllowed(String body) {
        var user = onboardedUser();

        patch(user, body)
                .then()
                .statusCode(400)
                .body("code", equalTo("VALIDATION_ERROR"));

        givenToken("USER", user)
                .get(PATH)
                .then()
                .body("email", equalTo(user.email()))
                .body("phoneNumber", equalTo(user.phoneNumber()))
                .body("fullName", equalTo("Alice Nguyen"));
    }

    @Test
    void shouldRejectNameThatIsTooLong() {
        patch(onboardedUser(), "{\"fullName\":\"" + "a".repeat(101) + "\"}")
                .then()
                .statusCode(400);
    }

    @Test
    void shouldNotUpdateProfileThatDoesNotExist() {
        patch(newUser(), "{\"fullName\":\"Bob\"}")
                .then()
                .statusCode(404)
                .body("code", equalTo("NOT_ONBOARDED"));
    }

    private NewUser onboardedUser() {
        var user = newUser();
        userService.onboard(user);
        return user;
    }

    private Response patch(NewUser user, String body) {
        return givenToken("USER", user)
                .contentType("application/json; charset=utf-8")
                .body(body)
                .patch(PATH);
    }

}
