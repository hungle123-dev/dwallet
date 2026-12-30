package com.dwallet.wallet.infrastructure.adapter.web;

import com.dwallet.wallet.AbstractIT;
import com.dwallet.wallet.application.domain.model.Account;
import io.restassured.response.Response;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.UUID;

import static org.hamcrest.Matchers.equalTo;
import static org.junit.jupiter.api.Assertions.assertEquals;

class PostingControllerIT extends AbstractIT {

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Test
    void shouldRecordTransferAndReturnSameResultWhenSentAgain() {
        //given two users
        var sender = walletWithBalance(500_000);
        var receiver = walletWithBalance(20_000);
        var request = transferRequest(UUID.randomUUID(), sender, receiver, "150000");

        //when transfer is sent, then it is recorded
        var first = sendPosting(request)
                .then()
                .statusCode(201)
                .body("entries[0].direction", equalTo("DEBIT"))
                .body("entries[0].balanceAfter", equalTo(350_000))
                .body("entries[1].direction", equalTo("CREDIT"))
                .body("entries[1].balanceAfter", equalTo(170_000))
                .extract().asString();

        //and sending it again returns the same result without moving money
        sendPosting(request)
                .then()
                .statusCode(200)
                .body(equalTo(first));
        assertEquals(350_000, balanceOf(sender));
        assertEquals(170_000, balanceOf(receiver));
    }

    @Test
    void shouldRejectReusedReferenceWithDifferentAmount() {
        //given recorded transfer
        var sender = walletWithBalance(500_000);
        var receiver = walletWithBalance(0);
        var referenceId = UUID.randomUUID();
        transfer(referenceId, sender, receiver, 150_000);

        //when same reference is sent with another amount, then it is rejected
        sendPosting(transferRequest(referenceId, sender, receiver, "150001"))
                .then()
                .statusCode(422)
                .body("code", equalTo("IDEMPOTENCY_KEY_REUSED"));
        assertEquals(350_000, balanceOf(sender));
    }

    @Test
    void shouldRejectTransferExceedingBalance() {
        //given poor sender
        var sender = walletWithBalance(1_000);
        var receiver = walletWithBalance(0);
        var referenceId = UUID.randomUUID();

        //when too much is transferred, then it is rejected
        sendPosting(transferRequest(referenceId, sender, receiver, "1001"))
                .then()
                .statusCode(422)
                .body("code", equalTo("INSUFFICIENT_FUNDS"));

        //and nothing is recorded
        assertEquals(0, recordedPostings(referenceId));
        assertEquals(1_000, balanceOf(sender));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "1000.5", "1000000000000001", "\"abc\"", "null"})
    void shouldRejectInvalidAmount(String amount) {
        //given two users
        var sender = walletWithBalance(5_000);
        var receiver = walletWithBalance(0);

        //when invalid amount is transferred, then it is rejected
        sendPosting(transferRequest(UUID.randomUUID(), sender, receiver, amount))
                .then()
                .statusCode(400)
                .body("code", equalTo("VALIDATION_ERROR"));
        assertEquals(5_000, balanceOf(sender));
    }

    @Test
    void shouldRejectDescriptionThatDatabaseCannotStore() {
        //given topup with NUL character in description
        var wallet = walletWithBalance(0);
        var request = topupRequest(UUID.randomUUID(), wallet, "a\\u0000b");

        //when it is sent, then it is rejected
        sendPosting(request)
                .then()
                .statusCode(400)
                .body("code", equalTo("VALIDATION_ERROR"));
    }

    @Test
    void shouldRecordTopup() {
        //given wallet
        var wallet = walletWithBalance(20_000);

        //when money is topped up, then it is recorded
        sendPosting(topupRequest(UUID.randomUUID(), wallet, "Nap tien"))
                .then()
                .statusCode(201)
                .body("postingType", equalTo("TOPUP_CREDIT"))
                .body("entries[1].direction", equalTo("CREDIT"))
                .body("entries[1].accountId", equalTo(wallet.getId().toString()))
                .body("entries[1].balanceAfter", equalTo(70_000));
        assertEquals(70_000, balanceOf(wallet));
    }

    @Test
    void shouldHoldWithdrawalWithFee() {
        //given wallet
        var wallet = walletWithBalance(500_000);

        //when withdrawal starts, then amount and fee are held
        sendPosting(withdrawalRequest(wallet, "WITHDRAW_HOLD", 3_300))
                .then()
                .statusCode(201)
                .body("postingType", equalTo("WITHDRAW_HOLD"))
                .body("amount.amount", equalTo(100_000))
                .body("fee.amount", equalTo(3_300))
                .body("entries[0].direction", equalTo("DEBIT"))
                .body("entries[0].amount.amount", equalTo(103_300))
                .body("entries[0].balanceAfter", equalTo(396_700));
        assertEquals(396_700, balanceOf(wallet));
    }

    @Test
    void shouldRejectNegativeFee() {
        //given wallet
        var wallet = walletWithBalance(500_000);

        //when fee is negative, then withdrawal is rejected
        sendPosting(withdrawalRequest(wallet, "WITHDRAW_HOLD", -1))
                .then()
                .statusCode(400)
                .body("code", equalTo("VALIDATION_ERROR"));
        assertEquals(500_000, balanceOf(wallet));
    }

    @ParameterizedTest
    @ValueSource(strings = {"WITHDRAW_RELEASE", "WITHDRAW_SETTLE"})
    void shouldNotEndWithdrawalOverRest(String postingType) {
        //given wallet
        var wallet = walletWithBalance(500_000);

        //when withdrawal is ended over rest, then it is rejected
        sendPosting(withdrawalRequest(wallet, postingType, 3_300))
                .then()
                .statusCode(400)
                .body("code", equalTo("VALIDATION_ERROR"));
    }

    @Test
    void shouldNotAcceptPostingFromUser() {
        //given two users
        var sender = walletWithBalance(5_000);
        var receiver = walletWithBalance(0);

        //when sender calls internal api, then it is rejected
        givenUser(sender.getOwnerId())
                .contentType("application/json")
                .body(transferRequest(UUID.randomUUID(), sender, receiver, "1000"))
                .post("/internal/postings")
                .then()
                .statusCode(403)
                .body("code", equalTo("ACCESS_DENIED"));
    }

    @Test
    void shouldAskToTryAgainWhenWalletIsBusy() {
        //given wallet held by another transaction
        var sender = walletWithBalance(5_000);
        var receiver = walletWithBalance(0);
        var referenceId = UUID.randomUUID();

        transactionTemplate.executeWithoutResult(status -> {
            jdbcTemplate.queryForList("SELECT id FROM accounts WHERE id = ? FOR UPDATE", sender.getId());

            //when transfer waits too long, then caller is asked to try again
            sendPosting(transferRequest(referenceId, sender, receiver, "1000"))
                    .then()
                    .statusCode(503)
                    .body("code", equalTo("DEPENDENCY_UNAVAILABLE"));
        });

        //and nothing is recorded
        assertEquals(0, recordedPostings(referenceId));
    }

    @Test
    void shouldAskToTryAgainWhenReferenceIsBeingRecorded() {
        //given transfer that is not committed yet
        var referenceId = UUID.randomUUID();
        var sender = walletWithBalance(5_000);
        var receiver = walletWithBalance(0);
        var otherSender = walletWithBalance(5_000);
        var otherReceiver = walletWithBalance(0);

        transactionTemplate.executeWithoutResult(status -> {
            transfer(referenceId, sender, receiver, 1_000);

            //when other users use the same reference, then caller is asked to try again
            sendPosting(transferRequest(referenceId, otherSender, otherReceiver, "1000"))
                    .then()
                    .statusCode(503)
                    .body("code", equalTo("DEPENDENCY_UNAVAILABLE"));
        });

        //and their money is not moved
        assertEquals(5_000, balanceOf(otherSender));
    }

    private Response sendPosting(String request) {
        return givenInternalService().body(request).post("/internal/postings");
    }

    private String topupRequest(UUID referenceId, Account wallet, String description) {
        return """
                {
                  "referenceId": "%s",
                  "postingType": "TOPUP_CREDIT",
                  "ownerId": "%s",
                  "amount": { "amount": 50000, "currency": "VND" },
                  "description": "%s"
                }
                """.formatted(referenceId, wallet.getOwnerId(), description);
    }

    private String withdrawalRequest(Account wallet, String postingType, long fee) {
        return """
                {
                  "referenceId": "%s",
                  "postingType": "%s",
                  "ownerId": "%s",
                  "amount": { "amount": 100000, "currency": "VND" },
                  "fee": { "amount": %d, "currency": "VND" }
                }
                """.formatted(UUID.randomUUID(), postingType, wallet.getOwnerId(), fee);
    }

    private String transferRequest(UUID referenceId, Account sender, Account receiver, String amount) {
        return """
                {
                  "referenceId": "%s",
                  "postingType": "TRANSFER",
                  "ownerId": "%s",
                  "counterpartyOwnerId": "%s",
                  "amount": { "amount": %s, "currency": "VND" }
                }
                """.formatted(referenceId, sender.getOwnerId(), receiver.getOwnerId(), amount);
    }

}
