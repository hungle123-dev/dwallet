package com.dwallet.wallet.application.domain.model;

import com.dwallet.wallet.application.exception.InvalidPostingException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class WithdrawalTest {

    @Test
    void shouldAddFeeToAmount() {
        assertEquals(103_300, withdrawal(100_000, 3_300).total());
    }

    @ParameterizedTest
    @CsvSource({"0, 3300", "-1, 3300", "100000, -1", "9223372036854775807, 1"})
    void shouldNotAcceptInvalidAmountOrFee(long amount, long fee) {
        //when amount or fee is invalid, then withdrawal is rejected
        assertThrows(InvalidPostingException.class, () -> withdrawal(amount, fee));
    }

    private Withdrawal withdrawal(long amount, long fee) {
        return new Withdrawal(UUID.randomUUID(), UUID.randomUUID(), amount, fee, null);
    }

}
