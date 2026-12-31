package com.dwallet.simulator.application.port;

import com.dwallet.simulator.application.domain.model.Payment;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface PaymentRepositoryPort {

    /**
     * @return giao dịch đang giữ mã này: giao dịch mới nếu mã chưa ai dùng, còn lại là giao dịch cũ
     */
    Payment createIfAbsent(Payment payment);

    //chỉ ghi khi giao dịch vẫn còn đúng như bản đã đọc
    boolean replace(Payment current, Payment next);

    Optional<Payment> findById(String id);

    Optional<Payment> findByReference(String reference);

    //cũ nhất trước
    List<Payment> findCompletedBetween(Instant from, Instant to);

}
