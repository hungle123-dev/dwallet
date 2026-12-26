package com.dwallet.wallet.infrastructure.adapter.web;

import com.dwallet.wallet.AbstractIT;
import com.dwallet.wallet.application.domain.model.Account;
import io.restassured.response.ValidatableResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;

class StatementIT extends AbstractIT {

    private static final String PATH = "/api/v1/wallets/me/statement";

    @Test
    void shouldListEntriesNewestFirst() {
        //given wallet that received money and then sent some of it
        var alice = walletWithBalance(500_000);
        var bob = walletWithBalance(0);
        var referenceId = UUID.randomUUID();
        transfer(referenceId, alice, bob, 150_000);

        //when owner asks for the statement, then the latest entry comes first
        statementOf(alice)
                .statusCode(200)
                .body("items.direction", contains("DEBIT", "CREDIT"))
                .body("items.postingType", contains("TRANSFER", "TOPUP_CREDIT"))
                .body("items.amount.amount", contains(150_000, 500_000))
                .body("items.balanceAfter.amount", contains(350_000, 500_000))
                .body("items[0].transactionReferenceId", equalTo(referenceId.toString()))
                .body("nextCursor", nullValue());
    }

    @Test
    void shouldNotRepeatOrSkipEntriesWhenNewOneArrivesBetweenPages() {
        //given wallet with three entries, read two at a time
        var alice = walletWithBalance(100_000);
        var bob = walletWithBalance(0);
        transfer(UUID.randomUUID(), alice, bob, 1_000);
        transfer(UUID.randomUUID(), alice, bob, 2_000);
        String cursor = givenUser(alice.getOwnerId())
                .queryParam("limit", 2)
                .get(PATH)
                .then()
                .body("items.amount.amount", contains(2_000, 1_000))
                .extract().path("nextCursor");

        //when new entry is recorded before the next page is read
        transfer(UUID.randomUUID(), alice, bob, 3_000);

        //then the next page continues where the first one ended
        givenUser(alice.getOwnerId())
                .queryParam("limit", 2)
                .queryParam("cursor", cursor)
                .get(PATH)
                .then()
                .body("items.amount.amount", contains(100_000))
                .body("nextCursor", nullValue());
    }

    @Test
    void shouldFilterByDayInVietnam() {
        var wallet = walletWithBalance(100_000);
        var today = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));

        givenUser(wallet.getOwnerId())
                .queryParam("from", today.toString())
                .queryParam("to", today.toString())
                .get(PATH)
                .then()
                .body("items", hasSize(1));

        givenUser(wallet.getOwnerId())
                .queryParam("from", today.plusDays(1).toString())
                .get(PATH)
                .then()
                .body("items", empty());

        givenUser(wallet.getOwnerId())
                .queryParam("to", today.minusDays(1).toString())
                .get(PATH)
                .then()
                .body("items", empty());
    }

    @ParameterizedTest
    @CsvSource({
            "limit, 0",
            "limit, 101",
            "limit, many",
            "cursor, not-a-cursor",
            "cursor, '***'",
            "from, yesterday"
    })
    void shouldRejectInvalidParameter(String name, String value) {
        givenUser(walletWithBalance(0).getOwnerId())
                .queryParam(name, value)
                .get(PATH)
                .then()
                .statusCode(400)
                .body("code", equalTo("VALIDATION_ERROR"));
    }

    @Test
    void shouldRejectRangeThatEndsBeforeItStarts() {
        givenUser(walletWithBalance(0).getOwnerId())
                .queryParam("from", "2026-02-01")
                .queryParam("to", "2026-01-31")
                .get(PATH)
                .then()
                .statusCode(400)
                .body("code", equalTo("VALIDATION_ERROR"));
    }

    @Test
    void shouldNotFindStatementOfWalletThatIsNotOpenedYet() {
        givenUser(UUID.randomUUID())
                .get(PATH)
                .then()
                .statusCode(404)
                .body("code", equalTo("RESOURCE_NOT_FOUND"));
    }

    @Test
    void shouldOnlyShowOwnEntries() {
        //given money between two other users
        transfer(UUID.randomUUID(), walletWithBalance(10_000), walletWithBalance(0), 10_000);
        var carol = walletWithBalance(0);

        statementOf(carol)
                .statusCode(200)
                .body("items", equalTo(List.of()));
    }

    private ValidatableResponse statementOf(Account wallet) {
        return givenUser(wallet.getOwnerId()).get(PATH).then();
    }

}
