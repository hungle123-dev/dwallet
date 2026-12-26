package com.dwallet.common.security;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CurrentUserTest {

    private final CurrentUser currentUser = new CurrentUser();

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void shouldReadIdFromSubject() {
        //given signed-in user
        var id = UUID.randomUUID();
        signIn("sub", id.toString());

        //when id is read, then it is the subject of the token
        assertEquals(id, currentUser.id());
    }

    @Test
    void shouldRejectSubjectThatIsNotUserId() {
        //given token with other subject
        signIn("sub", "alice");

        //when id is read, then token is rejected
        assertThrows(InvalidBearerTokenException.class, currentUser::id);
    }

    @Test
    void shouldRejectTokenWithoutSubject() {
        //given token without subject
        signIn("email", "alice@example.com");

        //when id is read, then token is rejected
        assertThrows(InvalidBearerTokenException.class, currentUser::id);
    }

    private void signIn(String claim, String value) {
        var token = Jwt.withTokenValue("token").header("alg", "none").claim(claim, value).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationConverter().convert(token));
    }

}
