package com.dwallet.transaction.application.port;

import com.dwallet.transaction.application.domain.model.Party;
import java.util.Optional;
import java.util.UUID;

public interface UserServicePort {

    Optional<Party> findByPhoneNumber(String phoneNumber);

    /**
     * Sai PIN, PIN bị khóa hoặc chưa đặt PIN thì ném lỗi của user-service.
     */
    Party verifyPin(UUID userId, String pin);

}
