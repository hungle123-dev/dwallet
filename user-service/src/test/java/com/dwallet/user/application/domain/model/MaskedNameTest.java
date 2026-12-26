package com.dwallet.user.application.domain.model;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MaskedNameTest {

    @ParameterizedTest
    @CsvSource({
            "Nguyễn Văn A, Nguyễn V*** A",
            "Trần Thị Thu Hà, Trần T*** T*** Hà",
            "Alice Nguyen, Alice N***",
            "Alice, A***",
            "'  Lê   Văn   Bo  ', Lê V*** Bo"
    })
    void shouldHideMiddleOfName(String fullName, String masked) {
        assertEquals(masked, MaskedName.of(fullName));
    }

    @ParameterizedTest
    @NullAndEmptySource
    void shouldMaskMissingName(String fullName) {
        assertEquals("***", MaskedName.of(fullName));
    }

}
