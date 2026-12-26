package com.dwallet.user.application.usecase;

import java.util.UUID;

public interface ChangePin {

    /**
     * @param currentPin bắt buộc nếu user đã có PIN
     */
    void changePin(UUID userId, String newPin, String currentPin);

}
