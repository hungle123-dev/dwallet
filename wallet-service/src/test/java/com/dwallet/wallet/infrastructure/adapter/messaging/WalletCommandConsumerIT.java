package com.dwallet.wallet.infrastructure.adapter.messaging;

import com.dwallet.common.event.inbox.InvalidEventException;
import com.dwallet.wallet.AbstractLedgerIT;
import com.dwallet.wallet.application.domain.model.Account;
import com.dwallet.wallet.application.domain.model.Withdrawal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.stream.Stream;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WalletCommandConsumerIT extends AbstractLedgerIT {

    private static final String COMPLETED = "WalletPostingCompleted";

    private static final String REJECTED = "WalletPostingRejected";

    @Autowired
    private WalletCommandConsumer consumer;

    @Autowired
    private JsonMapper jsonMapper;

    private final UUID referenceId = UUID.randomUUID();

    @AfterEach
    void removeFailure() {
        allowInserts();
    }

    @Test
    void shouldCreditWalletAndReply() {
        var wallet = walletWithBalance(0);

        send(WalletCommandConsumer.TOPIC, referenceId, creditWallet(UUID.randomUUID(), wallet.getOwnerId(), 500_000));

        //then reply is published with the reference as key
        var reply = jsonMapper.readTree(awaitMessage(WalletEventPublisher.TOPIC, 6, referenceId));
        assertEquals(COMPLETED, reply.get("eventType").asString());
        assertEquals(referenceId.toString(), reply.get("correlationId").asString());
        var payload = reply.get("payload");
        assertEquals(referenceId.toString(), payload.get("referenceId").asString());
        assertEquals("TOPUP_CREDIT", payload.get("postingType").asString());
        assertEquals(jdbcTemplate.queryForObject(
                "SELECT id FROM ledger_transactions WHERE reference_id = ?", UUID.class, referenceId).toString(),
                payload.get("ledgerTransactionId").asString());
        assertEquals(500_000, balanceOf(wallet));
    }

    @Test
    void shouldIgnoreCommandThatWasAlreadyProcessed() {
        var wallet = walletWithBalance(0);
        var command = creditWallet(UUID.randomUUID(), wallet.getOwnerId(), 500_000);

        consumer.consume(command);
        consumer.consume(command);

        assertEquals(List.of(COMPLETED), replies());
        assertEquals(500_000, balanceOf(wallet));
    }

    //bên gửi không nhận được câu trả lời nên phát lại lệnh bằng event mới
    @Test
    void shouldReplyAgainWithoutPostingAgainWhenCommandIsSentAgain() {
        var wallet = walletWithBalance(0);

        consumer.consume(creditWallet(UUID.randomUUID(), wallet.getOwnerId(), 500_000));
        consumer.consume(creditWallet(UUID.randomUUID(), wallet.getOwnerId(), 500_000));

        assertEquals(List.of(COMPLETED, COMPLETED), replies());
        assertEquals(1, recordedPostings(referenceId));
        assertEquals(500_000, balanceOf(wallet));
    }

    @ParameterizedTest
    @CsvSource({
            "SettleWithdrawal, WITHDRAW_SETTLE, 396700",
            "ReleaseFunds, WITHDRAW_RELEASE, 500000"
    })
    void shouldEndWithdrawalOfLockedWallet(String command, String postingType, long balance) {
        //given held money of a wallet that is locked afterwards
        var wallet = walletWithBalance(500_000);
        hold(wallet, referenceId);
        lockWallet(wallet);

        consumer.consume(endWithdrawal(command, referenceId, wallet.getOwnerId(), 100_000));

        assertEquals(List.of(COMPLETED), replies());
        assertEquals(postingType, lastReply("postingType"));
        assertEquals(balance, balanceOf(wallet));
    }

    @Test
    void shouldCreditLockedWallet() {
        var wallet = walletWithBalance(0);
        lockWallet(wallet);

        consumer.consume(creditWallet(UUID.randomUUID(), wallet.getOwnerId(), 500_000));

        assertEquals(List.of(COMPLETED), replies());
        assertEquals(500_000, balanceOf(wallet));
    }

    @Test
    void shouldRejectCommandAndContinueWithNextOne() {
        //given wallet without held money
        var wallet = walletWithBalance(0);

        //when its withdrawal is released, followed by a good command on the same partition
        send(WalletCommandConsumer.TOPIC, referenceId,
                endWithdrawal("ReleaseFunds", referenceId, wallet.getOwnerId(), 100_000));
        send(WalletCommandConsumer.TOPIC, referenceId, creditWallet(UUID.randomUUID(), wallet.getOwnerId(), 500_000));

        //then the first is rejected and the second is recorded
        await().atMost(TIMEOUT).until(() -> replies().size() == 2);
        assertEquals(List.of(REJECTED, COMPLETED), replies());
        assertEquals(1, recordedPostings(referenceId));
        assertEquals(500_000, balanceOf(wallet));
    }

    @ParameterizedTest
    @CsvSource({
            //khác số tiền đang giữ
            "SettleWithdrawal, 99000, VALIDATION_ERROR",
            "ReleaseFunds, 99000, VALIDATION_ERROR",
            "ReleaseFunds, 0, VALIDATION_ERROR",
            //mã này đã dùng để nạp số tiền khác
            "CreditWallet, 600000, IDEMPOTENCY_KEY_REUSED",
            "CreditWallet, -1, VALIDATION_ERROR"
    })
    void shouldReplyWithReasonOfRejection(String command, long amount, String code) {
        //given recorded top-up and held money
        var wallet = walletWithBalance(0);
        consumer.consume(creditWallet(UUID.randomUUID(), wallet.getOwnerId(), 500_000));
        hold(wallet, referenceId);

        var message = endWithdrawal(command, referenceId, wallet.getOwnerId(), amount);
        consumer.consume(message);
        consumer.consume(message);

        assertEquals(List.of(COMPLETED, REJECTED), replies());
        assertEquals(code, lastReply("code"));
        assertEquals(2, recordedPostings(referenceId));
        assertEquals(396_700, balanceOf(wallet));
    }

    @Test
    void shouldRejectEndOfWithdrawalWithoutWallet() {
        consumer.consume(endWithdrawal("SettleWithdrawal", referenceId, UUID.randomUUID(), 100_000));

        assertEquals(List.of(REJECTED), replies());
        assertEquals("WALLET_NOT_FOUND", lastReply("code"));
    }

    //tiền đã thu nên không được từ chối; gửi lại từ DLT sau khi ví được mở thì vẫn cộng được
    @Test
    void shouldSetCreditAsideWhenThereIsNoWallet() {
        var ownerId = UUID.randomUUID();
        var command = creditWallet(UUID.randomUUID(), ownerId, 500_000);

        send(WalletCommandConsumer.TOPIC, referenceId, command);

        awaitDeadLetter(WalletCommandConsumer.TOPIC, referenceId);
        assertEquals(List.of(), replies());

        var wallet = walletService.open(ownerId);
        send(WalletCommandConsumer.TOPIC, referenceId, command);
        await().atMost(TIMEOUT).until(() -> replies().equals(List.of(COMPLETED)));
        assertEquals(500_000, balanceOf(wallet));
    }

    @Test
    void shouldMoveMessageThatIsNotCommandToDeadLetterTopic() {
        var wallet = walletWithBalance(0);

        //when a broken message is followed by a good one
        send(WalletCommandConsumer.TOPIC, referenceId, command("DebitWallet", "{}"));
        send(WalletCommandConsumer.TOPIC, referenceId,
                creditWallet(UUID.randomUUID(), wallet.getOwnerId(), 500_000));

        //then it is set aside and does not block the good one
        awaitDeadLetter(WalletCommandConsumer.TOPIC, referenceId);
        await().atMost(TIMEOUT).until(() -> balanceOf(wallet) == 500_000);
    }

    //mỗi dòng chỉ sai đúng một chỗ
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "CreditWallet     | {'ownerId':'OWNER','amount':1000,'currency':'VND'}",
            "CreditWallet     | {'referenceId':'REFERENCE','amount':1000,'currency':'VND'}",
            "CreditWallet     | {'referenceId':'REFERENCE','ownerId':'OWNER','currency':'VND'}",
            "CreditWallet     | {'referenceId':'REFERENCE','ownerId':'OWNER','amount':1000}",
            "CreditWallet     | {'referenceId':'REFERENCE','ownerId':'OWNER','amount':1000,'currency':'USD'}",
            "CreditWallet     | {'referenceId':'REFERENCE','ownerId':'OWNER','amount':1.5,'currency':'VND'}",
            "CreditWallet     | {'referenceId':'REFERENCE','ownerId':'alice','amount':1000,'currency':'VND'}",
            "CreditWallet     | null",
            "ReleaseFunds     | {'referenceId':'REFERENCE','ownerId':'OWNER','amount':1000,'currency':'VND'}",
            "SettleWithdrawal | {'referenceId':'REFERENCE','ownerId':'OWNER','amount':1000,'currency':'VND'}",
            "DebitWallet      | {'referenceId':'REFERENCE','ownerId':'OWNER','amount':1000,'currency':'VND'}"
    }, quoteCharacter = '`')
    void shouldNotAcceptIncompleteOrUnknownCommand(String type, String payload) {
        var wallet = walletWithBalance(0);
        var message = command(type, payload.replace('\'', '"')
                .replace("REFERENCE", referenceId.toString())
                .replace("OWNER", wallet.getOwnerId().toString()));

        assertThrows(InvalidEventException.class, () -> consumer.consume(message));

        assertEquals(List.of(), replies());
        assertEquals(0, balanceOf(wallet));
    }

    @Test
    void shouldNotPostWhenReplyCannotBeSaved() {
        //given database that cannot save the reply for now
        var wallet = walletWithBalance(0);
        failInsert("outbox", "aggregate_id", referenceId, "lock_not_available");
        send(WalletCommandConsumer.TOPIC, referenceId, creditWallet(UUID.randomUUID(), wallet.getOwnerId(), 500_000));
        await().atMost(TIMEOUT).until(() -> insertAttempts() > 1);

        //then nothing is recorded
        assertEquals(0, recordedPostings(referenceId));

        //and when it recovers, money is added once
        allowInserts();
        await().atMost(TIMEOUT).until(() -> replies().equals(List.of(COMPLETED)));
        assertEquals(1, recordedPostings(referenceId));
        assertEquals(500_000, balanceOf(wallet));
    }

    @Test
    void shouldEndWithdrawalOnlyOnceWhenReleasedAndSettledAtTheSameTime() throws Exception {
        //given held money of many withdrawals
        var wallets = Stream.generate(() -> walletWithBalance(103_300)).limit(10).toList();
        wallets.forEach(wallet -> hold(wallet, wallet.getId()));

        //when every withdrawal is released and settled at the same time
        var outcomes = runTogether(wallets.stream()
                .flatMap(wallet -> Stream.of("ReleaseFunds", "SettleWithdrawal")
                        .<Callable<Boolean>>map(command -> () -> {
                            consumer.consume(endWithdrawal(command, wallet.getId(), wallet.getOwnerId(), 100_000));
                            return true;
                        }))
                .toList());

        //then each ends in exactly one way, and both commands are answered
        assertTrue(outcomes.stream().allMatch(Boolean.TRUE::equals), outcomes.toString());
        for (var wallet : wallets) {
            assertEquals(List.of(COMPLETED, REJECTED), replies(wallet.getId()).stream().sorted().toList());
            assertEquals(2, recordedPostings(wallet.getId()));
        }
    }

    private void hold(Account wallet, UUID withdrawalId) {
        postingService.holdWithdrawal(new Withdrawal(withdrawalId, wallet.getOwnerId(), 100_000, 3_300, null));
    }

    private String creditWallet(UUID eventId, UUID ownerId, long amount) {
        return command(eventId, "CreditWallet", """
                {"referenceId":"%s","ownerId":"%s","amount":%d,"currency":"VND","extra":true}
                """.formatted(referenceId, ownerId, amount));
    }

    private String endWithdrawal(String type, UUID withdrawalId, UUID ownerId, long amount) {
        return command(type, """
                {"referenceId":"%s","ownerId":"%s","amount":%d,"fee":3300,"currency":"VND"}
                """.formatted(withdrawalId, ownerId, amount));
    }

    private String command(String type, String payload) {
        return command(UUID.randomUUID(), type, payload);
    }

    private String command(UUID eventId, String type, String payload) {
        return """
                {"eventId":"%s","eventType":"%s","eventVersion":1,"payload":%s}
                """.formatted(eventId, type, payload);
    }

    private List<String> replies() {
        return replies(referenceId);
    }

    private List<String> replies(UUID reference) {
        return jdbcTemplate.queryForList(
                "SELECT event_type FROM outbox WHERE aggregate_id = ? ORDER BY seq", String.class, reference);
    }

    private String lastReply(String field) {
        return jdbcTemplate.queryForObject("""
                SELECT payload -> 'payload' ->> ? FROM outbox WHERE aggregate_id = ? ORDER BY seq DESC LIMIT 1
                """, String.class, field, referenceId);
    }

}
