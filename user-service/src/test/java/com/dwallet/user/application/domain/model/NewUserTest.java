package com.dwallet.user.application.domain.model;

import com.dwallet.user.application.exception.IncompleteAccountException;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertThrows;

class NewUserTest {

    @Test
    void shouldRequireEmail() {
        //when account has no email, then it is rejected
        assertThrows(IncompleteAccountException.class,
                () -> new NewUser(UUID.randomUUID(), null, "+84900000001", "Alice"));
    }

    @Test
    void shouldRequirePhoneNumber() {
        //when account has no phone number, then it is rejected
        assertThrows(IncompleteAccountException.class,
                () -> new NewUser(UUID.randomUUID(), "alice@example.com", null, "Alice"));
    }

}
