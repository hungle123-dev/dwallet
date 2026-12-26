package com.dwallet.user.application.port;

import com.dwallet.user.application.domain.model.TransactionPin;

import java.util.Optional;
import java.util.UUID;

public interface TransactionPinRepositoryPort {

    /**
     * @return {@code false} nếu user này đã có PIN
     */
    boolean createIfAbsent(UUID userId, String hash);

    /**
     * Khóa dòng PIN của user cho tới khi transaction kết thúc.
     */
    Optional<TransactionPin> lock(UUID userId);

    void update(TransactionPin pin);

}
