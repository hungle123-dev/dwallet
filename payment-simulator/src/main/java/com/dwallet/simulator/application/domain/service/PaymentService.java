package com.dwallet.simulator.application.domain.service;

import com.dwallet.simulator.application.domain.model.Direction;
import com.dwallet.simulator.application.domain.model.Payment;
import com.dwallet.simulator.application.domain.model.PaymentStatus;
import com.dwallet.simulator.application.domain.model.SimulatorSettings;
import com.dwallet.simulator.application.exception.ReferenceReusedException;
import com.dwallet.simulator.application.port.PaymentRepositoryPort;
import com.dwallet.simulator.application.port.PaymentWebPort;
import com.dwallet.simulator.application.port.WebhookPort;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

@Service
@AllArgsConstructor
public class PaymentService implements PaymentWebPort {

    private static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyyMMdd").withZone(VIETNAM);

    private static final long MISMATCH = 1_000;

    private final PaymentRepositoryPort repositoryPort;

    private final WebhookPort webhookPort;

    private final SimulatorSettings settings;

    private final Clock clock;

    private final SecureRandom random = new SecureRandom();

    @Override
    public Payment openCheckout(String reference, long amount) {
        return save(newPayment(Direction.PAYIN, reference, amount));
    }

    @Override
    public Optional<Payment> readCheckout(String checkoutId) {
        return repositoryPort.findById(checkoutId).filter(payment -> payment.direction() == Direction.PAYIN);
    }

    @Override
    public Optional<Payment> finishCheckout(String checkoutId, boolean paid) {
        var payment = readCheckout(checkoutId);
        if (payment.isEmpty() || !payment.get().isPending()) {
            return payment;
        }
        var pending = payment.get();
        var finished = paid
                ? pending.succeed(clock.instant())
                : pending.fail("PAYMENT_DECLINED", clock.instant());
        //bấm hai nút cùng lúc thì chỉ một kết quả được ghi và báo đi
        if (!repositoryPort.replace(pending, finished)) {
            return readCheckout(checkoutId);
        }
        webhookPort.announce(finished);
        return Optional.of(finished);
    }

    //kết quả được chọn trước khi lưu, nên gửi lại cùng mã luôn nhận đúng kết quả cũ
    @Override
    public Payment payOut(String reference, long amount) {
        var payment = newPayment(Direction.PAYOUT, reference, amount);
        return save(random.nextDouble() < settings.failureRate()
                ? payment.fail("BANK_ACCOUNT_INVALID", clock.instant())
                : payment.succeed(clock.instant()));
    }

    @Override
    public Optional<Payment> read(String reference) {
        return repositoryPort.findByReference(reference);
    }

    @Override
    public List<Payment> readSettlement(LocalDate date) {
        var payments = new ArrayList<>(repositoryPort.findCompletedBetween(
                date.atStartOfDay(VIETNAM).toInstant(), date.plusDays(1).atStartOfDay(VIETNAM).toInstant()));
        if (settings.settlementMismatch() && !payments.isEmpty()) {
            var first = payments.getFirst();
            payments.set(0, first.toBuilder().amount(first.amount() + MISMATCH).build());
        }
        return payments;
    }

    private Payment save(Payment payment) {
        var saved = repositoryPort.createIfAbsent(payment);
        if (saved.direction() != payment.direction() || saved.amount() != payment.amount()) {
            throw new ReferenceReusedException();
        }
        return saved;
    }

    //mã ngẫu nhiên: chạy lại không trùng mã cũ, và không đoán được trang thanh toán của người khác
    private Payment newPayment(Direction direction, String reference, long amount) {
        var now = clock.instant();
        return Payment.builder()
                .id((direction == Direction.PAYIN ? "sess_" : "payout_") + randomHex(16))
                .reference(reference)
                .providerRef("SIM-" + DAY.format(now) + "-" + randomHex(6))
                .direction(direction)
                .amount(amount)
                .status(PaymentStatus.PENDING)
                .createdAt(now)
                .build();
    }

    private String randomHex(int bytes) {
        var value = new byte[bytes];
        random.nextBytes(value);
        return HexFormat.of().formatHex(value);
    }

}
