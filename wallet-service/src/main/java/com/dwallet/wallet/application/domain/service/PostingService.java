package com.dwallet.wallet.application.domain.service;

import com.dwallet.wallet.application.domain.model.Account;
import com.dwallet.wallet.application.domain.model.AccountType;
import com.dwallet.wallet.application.domain.model.LedgerEntry;
import com.dwallet.wallet.application.domain.model.LedgerTransaction;
import com.dwallet.wallet.application.domain.model.Posting;
import com.dwallet.wallet.application.domain.model.PostingLine;
import com.dwallet.wallet.application.domain.model.PostingResult;
import com.dwallet.wallet.application.domain.model.PostingType;
import com.dwallet.wallet.application.domain.model.Topup;
import com.dwallet.wallet.application.domain.model.Transfer;
import com.dwallet.wallet.application.domain.model.Withdrawal;
import com.dwallet.wallet.application.exception.IdempotencyKeyReusedException;
import com.dwallet.wallet.application.exception.InvalidPostingException;
import com.dwallet.wallet.application.exception.InvalidStateTransitionException;
import com.dwallet.wallet.application.exception.WalletNotFoundException;
import com.dwallet.wallet.application.port.AccountRepositoryPort;
import com.dwallet.wallet.application.port.LedgerRepositoryPort;
import com.dwallet.wallet.application.port.PostingWebPort;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;

import static com.dwallet.wallet.application.domain.model.AccountType.SYSTEM_FEE_REVENUE;
import static com.dwallet.wallet.application.domain.model.AccountType.SYSTEM_PAYOUT_SETTLEMENT;
import static com.dwallet.wallet.application.domain.model.AccountType.SYSTEM_TOPUP_SETTLEMENT;
import static com.dwallet.wallet.application.domain.model.AccountType.SYSTEM_WITHDRAW_SUSPENSE;
import static com.dwallet.wallet.application.domain.model.PostingLine.credit;
import static com.dwallet.wallet.application.domain.model.PostingLine.debit;
import static com.dwallet.wallet.application.domain.model.PostingType.TOPUP_CREDIT;
import static com.dwallet.wallet.application.domain.model.PostingType.TRANSFER;
import static com.dwallet.wallet.application.domain.model.PostingType.WITHDRAW_HOLD;
import static com.dwallet.wallet.application.domain.model.PostingType.WITHDRAW_RELEASE;
import static com.dwallet.wallet.application.domain.model.PostingType.WITHDRAW_SETTLE;

@Service
@AllArgsConstructor
public class PostingService implements PostingWebPort {

    private final AccountRepositoryPort accountPort;

    private final LedgerRepositoryPort ledgerPort;

    private final Clock clock;

    @Override
    @Transactional
    public PostingResult transfer(Transfer transfer) {
        var accounts = accountPort.lock(Set.of(transfer.senderId(), transfer.receiverId()), Set.of());
        var sender = findWallet(accounts, transfer.senderId());
        var receiver = findWallet(accounts, transfer.receiverId());
        return post(TRANSFER, transfer, List.of(
                debit(sender, transfer.amount()),
                credit(receiver, transfer.amount())));
    }

    @Override
    @Transactional
    public PostingResult topup(Topup topup) {
        var accounts = accountPort.lock(Set.of(topup.ownerId()), Set.of(SYSTEM_TOPUP_SETTLEMENT));
        var settlement = findSystemAccount(accounts, SYSTEM_TOPUP_SETTLEMENT);
        var wallet = findWallet(accounts, topup.ownerId());
        return post(TOPUP_CREDIT, topup, List.of(
                debit(settlement, topup.amount()),
                credit(wallet, topup.amount())));
    }

    @Override
    @Transactional
    public PostingResult holdWithdrawal(Withdrawal withdrawal) {
        var accounts = accountPort.lock(Set.of(withdrawal.ownerId()), Set.of(SYSTEM_WITHDRAW_SUSPENSE));
        return post(WITHDRAW_HOLD, withdrawal, holdLines(accounts, withdrawal));
    }

    @Override
    @Transactional
    public PostingResult releaseWithdrawal(Withdrawal withdrawal) {
        var accounts = accountPort.lock(Set.of(withdrawal.ownerId()), Set.of(SYSTEM_WITHDRAW_SUSPENSE));
        requireHeld(accounts, withdrawal, WITHDRAW_SETTLE);
        return post(WITHDRAW_RELEASE, withdrawal, List.of(
                debit(findSystemAccount(accounts, SYSTEM_WITHDRAW_SUSPENSE), withdrawal.total()),
                credit(findWallet(accounts, withdrawal.ownerId()), withdrawal.total())));
    }

    @Override
    @Transactional
    public PostingResult settleWithdrawal(Withdrawal withdrawal) {
        var accounts = accountPort.lock(Set.of(withdrawal.ownerId()),
                Set.of(SYSTEM_WITHDRAW_SUSPENSE, SYSTEM_PAYOUT_SETTLEMENT, SYSTEM_FEE_REVENUE));
        requireHeld(accounts, withdrawal, WITHDRAW_RELEASE);
        var lines = new ArrayList<>(List.of(
                debit(findSystemAccount(accounts, SYSTEM_WITHDRAW_SUSPENSE), withdrawal.total()),
                credit(findSystemAccount(accounts, SYSTEM_PAYOUT_SETTLEMENT), withdrawal.amount())));
        if (withdrawal.fee() > 0) {
            lines.add(credit(findSystemAccount(accounts, SYSTEM_FEE_REVENUE), withdrawal.fee()));
        }
        return post(WITHDRAW_SETTLE, withdrawal, lines);
    }

    /**
     * Tài khoản tạm giữ là quỹ chung: không đối chiếu với lần giữ tiền thì một lệnh sai lấy được tiền của người khác.
     * Phải gọi sau khi khóa, để hoàn tiền và quyết toán chạy cùng lúc thì lệnh sau thấy lệnh trước.
     */
    private void requireHeld(List<Account> accounts, Withdrawal withdrawal, PostingType otherEnding) {
        var holdLines = holdLines(accounts, withdrawal);
        var held = ledgerPort.read(withdrawal.referenceId(), WITHDRAW_HOLD)
                .orElseThrow(() -> new InvalidStateTransitionException(withdrawal.referenceId()));
        if (!held.matches(withdrawal, holdLines)) {
            throw new InvalidPostingException("Wallet, amount or fee is different from the held money");
        }
        if (ledgerPort.read(withdrawal.referenceId(), otherEnding).isPresent()) {
            throw new InvalidStateTransitionException(withdrawal.referenceId());
        }
    }

    private List<PostingLine> holdLines(List<Account> accounts, Withdrawal withdrawal) {
        return List.of(
                debit(findWallet(accounts, withdrawal.ownerId()), withdrawal.total()),
                credit(findSystemAccount(accounts, SYSTEM_WITHDRAW_SUSPENSE), withdrawal.total()));
    }

    private PostingResult post(PostingType type, Posting posting, List<PostingLine> lines) {
        //đọc sau khi đã khóa: lệnh trùng chạy cùng lúc phải chờ, rồi mới thấy kết quả của lệnh đầu
        var recorded = ledgerPort.read(posting.referenceId(), type);
        if (recorded.isPresent()) {
            return returnRecorded(recorded.get(), posting, lines);
        }

        moveMoney(type, lines);

        //bút toán lưu số dư sau khi chuyển, nên phải tạo sau moveMoney
        var transaction = ledgerPort.create(toTransaction(type, posting, lines));
        lines.forEach(line -> accountPort.update(line.account()));
        return new PostingResult(transaction, true);
    }

    private PostingResult returnRecorded(LedgerTransaction recorded, Posting posting, List<PostingLine> lines) {
        if (!recorded.matches(posting, lines)) {
            throw new IdempotencyKeyReusedException(posting.referenceId());
        }
        return new PostingResult(recorded, false);
    }

    private void moveMoney(PostingType type, List<PostingLine> lines) {
        if (type.isActiveWalletRequired()) {
            lines.forEach(line -> line.account().requireActive());
        }
        for (var line : lines) {
            switch (line.direction()) {
                case DEBIT -> line.account().withdraw(line.amount());
                case CREDIT -> line.account().deposit(line.amount());
            }
        }
    }

    private LedgerTransaction toTransaction(PostingType type, Posting posting, List<PostingLine> lines) {
        return LedgerTransaction.builder()
                .referenceId(posting.referenceId())
                .postingType(type)
                .currency(lines.getFirst().account().getCurrency())
                .amount(posting.amount())
                .fee(posting.fee())
                .description(posting.description())
                .createdAt(clock.instant())
                .entries(IntStream.range(0, lines.size())
                        .mapToObj(index -> toEntry(index + 1, lines.get(index)))
                        .toList())
                .build();
    }

    private LedgerEntry toEntry(int lineNo, PostingLine line) {
        return LedgerEntry.builder()
                .lineNo(lineNo)
                .accountId(line.account().getId())
                .accountSeq(line.account().getLastSeq())
                .direction(line.direction())
                .amount(line.amount())
                .balanceAfter(line.account().getBalance())
                .build();
    }

    private Account findWallet(List<Account> accounts, UUID ownerId) {
        return accounts.stream()
                .filter(account -> ownerId.equals(account.getOwnerId()))
                .findFirst()
                .orElseThrow(() -> new WalletNotFoundException(ownerId));
    }

    private Account findSystemAccount(List<Account> accounts, AccountType type) {
        return accounts.stream()
                .filter(account -> account.getType() == type)
                .findFirst()
                .orElseThrow();
    }

}
