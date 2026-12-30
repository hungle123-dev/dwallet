package com.dwallet.user.application.domain.service;

import com.dwallet.user.application.domain.model.TransactionPin;
import com.dwallet.user.application.domain.model.UserSummary;
import com.dwallet.user.application.domain.model.WeakPin;
import com.dwallet.user.application.exception.CurrentPinRequiredException;
import com.dwallet.user.application.exception.InvalidFaceCheckException;
import com.dwallet.user.application.exception.InvalidPinException;
import com.dwallet.user.application.exception.NotOnboardedException;
import com.dwallet.user.application.exception.PinLockedException;
import com.dwallet.user.application.exception.PinNotSetException;
import com.dwallet.user.application.exception.WeakPinException;
import com.dwallet.user.application.port.FaceCheckRepositoryPort;
import com.dwallet.user.application.port.PinWebPort;
import com.dwallet.user.application.port.TransactionPinRepositoryPort;
import com.dwallet.user.application.port.UserRepositoryPort;
import lombok.AllArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.UUID;

@Service
@AllArgsConstructor
public class PinService implements PinWebPort {

    private final UserRepositoryPort userPort;

    private final TransactionPinRepositoryPort pinPort;

    private final FaceCheckRepositoryPort faceCheckPort;

    private final PasswordEncoder passwordEncoder;

    private final Clock clock;

    //lần nhập sai vẫn phải được lưu dù request trả lỗi, nếu không bộ đếm không bao giờ tăng
    @Override
    @Transactional(noRollbackFor = {InvalidPinException.class, PinLockedException.class})
    public void changePin(UUID userId, String newPin, String currentPin) {
        userPort.read(userId).orElseThrow(NotOnboardedException::new);
        if (WeakPin.matches(newPin)) {
            throw new WeakPinException();
        }
        var hash = passwordEncoder.encode(newPin);
        if (pinPort.createIfAbsent(userId, hash)) {
            return;
        }
        if (currentPin == null) {
            throw new CurrentPinRequiredException();
        }
        var pin = check(userId, currentPin);
        pin.changeHash(hash);
        pinPort.update(pin);
    }

    @Override
    @Transactional(noRollbackFor = {
            InvalidPinException.class, PinLockedException.class, InvalidFaceCheckException.class})
    public UserSummary verifyPin(UUID userId, String pin, String faceCheckToken) {
        var user = userPort.read(userId).orElseThrow(NotOnboardedException::new);
        pinPort.update(check(userId, pin));
        //sau PIN: sai PIN thì mã vẫn còn dùng được
        if (faceCheckToken != null && !faceCheckPort.use(userId, faceCheckToken, clock.instant())) {
            throw new InvalidFaceCheckException();
        }
        return UserSummary.of(user);
    }

    //khóa dòng trước khi đọc bộ đếm, để nhiều lần đoán cùng lúc không được tính là một
    private TransactionPin check(UUID userId, String rawPin) {
        var pin = pinPort.lock(userId).orElseThrow(PinNotSetException::new);
        var now = clock.instant();
        if (pin.isLockedAt(now)) {
            throw new PinLockedException(pin.getLockedUntil());
        }
        if (passwordEncoder.matches(rawPin, pin.getHash())) {
            pin.clearFailures();
            return pin;
        }
        pin.recordFailure(now);
        pinPort.update(pin);
        if (pin.isLockedAt(now)) {
            throw new PinLockedException(pin.getLockedUntil());
        }
        throw new InvalidPinException(pin.remainingAttempts());
    }

}
