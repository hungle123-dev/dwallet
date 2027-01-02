package com.dwallet.user.infrastructure.adapter.persistence;

import com.dwallet.user.AbstractIT;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DatabaseErrorIT extends AbstractIT {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    //lỗi ngoài dự kiến được ghi vào log nguyên văn
    @Test
    void shouldNotPutUserDataInErrorMessage() {
        var user = newUser();

        var error = assertThrows(DataIntegrityViolationException.class, () -> jdbcTemplate.update(
                "INSERT INTO users (id, email, phone_number, kyc_status) VALUES (?, ?, ?, 'UNKNOWN')",
                user.id(), user.email(), user.phoneNumber()));

        assertTrue(error.getMessage().contains("chk_users_kyc_status"), error.getMessage());
        assertFalse(error.getMessage().contains(user.email()), error.getMessage());
    }

}
