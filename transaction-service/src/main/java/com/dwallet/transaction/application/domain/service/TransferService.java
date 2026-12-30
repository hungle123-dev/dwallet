package com.dwallet.transaction.application.domain.service;

import com.dwallet.transaction.application.domain.model.Party;
import com.dwallet.transaction.application.domain.model.PostingOutcome;
import com.dwallet.transaction.application.domain.model.Transaction;
import com.dwallet.transaction.application.domain.model.TransactionStatus;
import com.dwallet.transaction.application.domain.model.TransactionType;
import com.dwallet.transaction.application.domain.model.TransferCommand;
import com.dwallet.transaction.application.exception.AmountTooSmallException;
import com.dwallet.transaction.application.exception.IdempotencyKeyReusedException;
import com.dwallet.transaction.application.exception.KycRequiredException;
import com.dwallet.transaction.application.exception.RecipientNotFoundException;
import com.dwallet.transaction.application.exception.ServiceUnavailableException;
import com.dwallet.transaction.application.exception.UserServiceRejectedException;
import com.dwallet.transaction.application.exception.SelfTransferException;
import com.dwallet.transaction.application.port.TransactionRepositoryPort;
import com.dwallet.transaction.application.port.TransferWebPort;
import com.dwallet.transaction.application.port.UserServicePort;
import com.dwallet.transaction.application.port.WalletServicePort;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.HexFormat;

@Service
@AllArgsConstructor
public class TransferService implements TransferWebPort {

    private static final long MINIMUM_AMOUNT = 1_000;

    private static final int POSTING_ATTEMPTS = 3;

    private final TransactionRepositoryPort repositoryPort;

    private final UserServicePort userPort;

    private final WalletServicePort walletPort;

    private final TransactionRecorder recorder;

    private final Clock clock;

    @Override
    public Transaction transfer(TransferCommand command) {
        if (command.getAmount() < MINIMUM_AMOUNT) {
            throw new AmountTooSmallException();
        }
        var requestHash = hash(command);
        var existing = repositoryPort.findByIdempotencyKey(command.getUserId(), command.getIdempotencyKey());
        if (existing.isPresent()) {
            return replay(existing.get(), requestHash);
        }

        //sổ cái đang không dùng được thì từ chối sớm, chưa tạo gì
        if (!walletPort.isAvailable()) {
            throw new ServiceUnavailableException("wallet-service", null);
        }

        //kiểm hết rồi mới tạo giao dịch: PIN không được lưu nên không kiểm lại về sau được
        var recipient = userPort.findByPhoneNumber(command.getRecipientPhone())
                .orElseThrow(RecipientNotFoundException::new);
        if (recipient.id().equals(command.getUserId())) {
            throw new SelfTransferException();
        }
        Party sender;
        try {
            sender = userPort.verifyPin(command.getUserId(), command.getPin(), command.getFaceCheckToken());
        } catch (UserServiceRejectedException e) {
            //request trùng chạy cùng lúc có thể đã dùng mất mã khuôn mặt và tạo giao dịch
            return replay(repositoryPort.findByIdempotencyKey(command.getUserId(), command.getIdempotencyKey())
                    .orElseThrow(() -> e), requestHash);
        }
        if (!sender.isVerified()) {
            throw new KycRequiredException();
        }

        //user-service đã nhận mã thì mã đúng; mã sai thì lời gọi trên đã ném lỗi
        var faceChecked = command.getFaceCheckToken() != null;
        var created = recorder.start(newTransfer(command, requestHash, sender, recipient), faceChecked);
        if (created.isEmpty()) {
            //một request trùng chạy cùng lúc đã tạo trước
            return replay(repositoryPort.findByIdempotencyKey(command.getUserId(), command.getIdempotencyKey())
                    .orElseThrow(), requestHash);
        }
        return post(created.get());
    }

    private Transaction post(Transaction transaction) {
        var outcome = sendPosting(transaction);
        return switch (outcome.result()) {
            case POSTED -> recorder.complete(transaction.getId());
            case REJECTED -> recorder.fail(transaction.getId(), outcome.code());
            case UNKNOWN, NOT_SENT -> transaction;
        };
    }

    //gửi lại được vì sổ cái không ghi trùng
    private PostingOutcome sendPosting(Transaction transaction) {
        var outcome = walletPort.post(transaction);
        var unanswered = outcome.result() == PostingOutcome.Result.UNKNOWN;
        for (int attempt = 1; attempt < POSTING_ATTEMPTS && isUndecided(outcome); attempt++) {
            Backoff.pause(attempt);
            outcome = walletPort.post(transaction);
            //lần trước có thể vẫn đang chờ và ghi sau đó, nên lời từ chối lúc này chưa kết luận được
            if (unanswered && outcome.result() == PostingOutcome.Result.REJECTED) {
                return PostingOutcome.unknown();
            }
            unanswered = unanswered || outcome.result() == PostingOutcome.Result.UNKNOWN;
        }
        return outcome;
    }

    private boolean isUndecided(PostingOutcome outcome) {
        return outcome.result() == PostingOutcome.Result.UNKNOWN
                || outcome.result() == PostingOutcome.Result.NOT_SENT;
    }

    private Transaction replay(Transaction transaction, String requestHash) {
        if (!transaction.getRequestHash().equals(requestHash)) {
            throw new IdempotencyKeyReusedException();
        }
        return transaction;
    }

    private Transaction newTransfer(TransferCommand command, String requestHash, Party sender, Party recipient) {
        return Transaction.builder()
                .type(TransactionType.TRANSFER)
                .status(TransactionStatus.PROCESSING)
                .userId(command.getUserId())
                .counterpartyUserId(recipient.id())
                .senderName(sender.maskedName())
                .counterpartyName(recipient.maskedName())
                .senderEmail(sender.email())
                .counterpartyEmail(recipient.email())
                .amount(command.getAmount())
                .currency(command.getCurrency())
                .description(command.getDescription())
                .idempotencyKey(command.getIdempotencyKey())
                .requestHash(requestHash)
                .createdAt(clock.instant())
                .build();
    }

    //không đưa PIN vào: PIN chỉ có 1 triệu khả năng, ai đọc được database là dò ra
    private String hash(TransferCommand command) {
        var description = command.getDescription() == null ? "" : "\n" + command.getDescription();
        var request = command.getRecipientPhone() + "\n" + command.getAmount() + "\n" + command.getCurrency()
                + description;
        try {
            var digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(request.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

}
