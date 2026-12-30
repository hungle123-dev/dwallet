package com.dwallet.transaction.application.port;

import com.dwallet.transaction.application.domain.model.Party;
import java.util.Optional;
import java.util.UUID;

public interface UserServicePort {

    Optional<Party> findByPhoneNumber(String phoneNumber);

    /**
     * Sai PIN, PIN bị khóa, chưa đặt PIN, hoặc mã xác thực khuôn mặt không dùng được thì ném lỗi của user-service.
     *
     * @param faceCheckToken trống nếu không kèm; trả về bình thường nghĩa là mã đúng và đã bị dùng mất
     */
    Party verifyPin(UUID userId, String pin, String faceCheckToken);

}
