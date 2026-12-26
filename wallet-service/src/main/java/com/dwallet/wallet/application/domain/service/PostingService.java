package com.dwallet.wallet.application.domain.service;

import com.dwallet.wallet.application.domain.model.Account;
import com.dwallet.wallet.application.domain.model.AccountType;
import com.dwallet.wallet.application.domain.model.Direction;
import com.dwallet.wallet.application.domain.model.LedgerEntry;
import com.dwallet.wallet.application.domain.model.LedgerTransaction;
import com.dwallet.wallet.application.domain.model.Posting;
import com.dwallet.wallet.application.domain.model.PostingResult;
import com.dwallet.wallet.application.domain.model.Topup;
import com.dwallet.wallet.application.domain.model.Transfer;
import com.dwallet.wallet.application.exception.IdempotencyKeyReusedException;
import com.dwallet.wallet.application.exception.WalletNotFoundException;
import com.dwallet.wallet.application.port.AccountRepositoryPort;
import com.dwallet.wallet.application.port.LedgerRepositoryPort;
import com.dwallet.wallet.application.port.PostingWebPort;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static com.dwallet.wallet.application.domain.model.AccountType.SYSTEM_TOPUP_SETTLEMENT;
import static com.dwallet.wallet.application.domain.model.Direction.CREDIT;
import static com.dwallet.wallet.application.domain.model.Direction.DEBIT;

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

        return post(transfer, sender, receiver);
    }

    @Override
    @Transactional
    public PostingResult topup(Topup topup) {
        var accounts = accountPort.lock(Set.of(topup.ownerId()), Set.of(SYSTEM_TOPUP_SETTLEMENT));
        var settlement = findSystemAccount(accounts, SYSTEM_TOPUP_SETTLEMENT);
        var wallet = findWallet(accounts, topup.ownerId());

        return post(topup, settlement, wallet);
    }

    private PostingResult post(Posting posting, Account from, Account to) {
        //đọc sau khi đã khóa: lệnh trùng chạy cùng lúc phải chờ, rồi mới thấy kết quả của lệnh đầu
        var recorded = ledgerPort.read(posting.referenceId(), posting.type());
        if (recorded.isPresent()) {
            return returnRecorded(recorded.get(), posting, from, to);
        }

        moveMoney(posting, from, to);
        //bút toán lưu số dư sau khi chuyển, nên phải tạo sau moveMoney

        var transaction = ledgerPort.create(toTransaction(posting, from, to));
        accountPort.update(from);
        accountPort.update(to);
        return new PostingResult(transaction, true);
    }

    private PostingResult returnRecorded(LedgerTransaction recorded, Posting posting, Account from, Account to) {
        if (!recorded.matches(posting.amount(), from.getId(), to.getId())) {
            throw new IdempotencyKeyReusedException(posting.referenceId());
        }
        return new PostingResult(recorded, false);
    }

    private void moveMoney(Posting posting, Account from, Account to) {
        if (posting.type().isActiveWalletRequired()) {
            from.requireActive();
            to.requireActive();
        }
        from.withdraw(posting.amount());
        to.deposit(posting.amount());
    }

    private LedgerTransaction toTransaction(Posting posting, Account from, Account to) {
        return LedgerTransaction.builder()
                .referenceId(posting.referenceId())
                .postingType(posting.type())
                .currency(from.getCurrency())
                .amount(posting.amount())
                .description(posting.description())
                .createdAt(clock.instant())
                .entries(List.of(
                        toEntry(1, DEBIT, posting.amount(), from),
                        toEntry(2, CREDIT, posting.amount(), to)))
                .build();
    }

    private LedgerEntry toEntry(int lineNo, Direction direction, long amount, Account account) {
        return LedgerEntry.builder()
                .lineNo(lineNo)
                .accountId(account.getId())
                .accountSeq(account.getLastSeq())
                .direction(direction)
                .amount(amount)
                .balanceAfter(account.getBalance())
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
