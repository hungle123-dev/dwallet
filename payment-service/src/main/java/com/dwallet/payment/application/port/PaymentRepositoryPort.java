package com.dwallet.payment.application.port;

import com.dwallet.payment.application.domain.model.Payment;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PaymentRepositoryPort {

    /**
     * @return khoản thu của giao dịch này: khoản mới nếu chưa có, còn lại là khoản đã có từ trước
     */
    Payment createIfAbsent(Payment payment);

    //khóa dòng cho tới hết transaction
    Optional<Payment> lock(UUID id);

    Optional<Payment> lockBySessionId(String sessionId);

    void update(Payment payment);

    //khoản thu đã tới giờ hỏi cổng thanh toán, tới giờ trước thì đứng trước
    List<Payment> findToCheck(Instant now, int limit);

}
