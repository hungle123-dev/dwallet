package com.dwallet.user.application.domain.service;

import com.dwallet.user.application.domain.model.TransactionPin;
import com.dwallet.user.application.domain.model.User;
import com.dwallet.user.application.exception.CurrentPinRequiredException;
import com.dwallet.user.application.exception.InvalidFaceCheckException;
import com.dwallet.user.application.exception.InvalidPinException;
import com.dwallet.user.application.exception.NotOnboardedException;
import com.dwallet.user.application.exception.PinLockedException;
import com.dwallet.user.application.exception.PinNotSetException;
import com.dwallet.user.application.exception.WeakPinException;
import com.dwallet.user.application.port.FaceCheckRepositoryPort;
import com.dwallet.user.application.port.TransactionPinRepositoryPort;
import com.dwallet.user.application.port.UserRepositoryPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PinServiceTest {

    private static final Instant NOW = Instant.parse("2026-03-01T00:00:00Z");

    private final UserRepositoryPort userPort = mock(UserRepositoryPort.class);

    private final TransactionPinRepositoryPort pinPort = mock(TransactionPinRepositoryPort.class);

    private final FaceCheckRepositoryPort faceCheckPort = mock(FaceCheckRepositoryPort.class);

    //cost thấp nhất cho test chạy nhanh
    private final PasswordEncoder encoder = new BCryptPasswordEncoder(4);

    private final PinService service =
            new PinService(userPort, pinPort, faceCheckPort, encoder, Clock.fixed(NOW, ZoneOffset.UTC));

    private final UUID userId = UUID.randomUUID();

    private final TransactionPin pin = TransactionPin.builder()
            .userId(userId)
            .hash(encoder.encode("281947"))
            .build();

    @BeforeEach
    void setUp() {
        var user = User.builder().id(userId).fullName("Nguyễn Văn An").build();
        when(userPort.read(userId)).thenReturn(Optional.of(user));
        when(pinPort.lock(userId)).thenReturn(Optional.of(pin));
    }

    @Test
    void shouldReturnMaskedNameAndClearFailuresWhenPinIsCorrect() {
        pin.recordFailure(NOW);

        var result = service.verifyPin(userId, "281947", null);

        assertEquals("Nguyễn V*** An", result.maskedName());
        assertEquals(0, pin.getFailedAttempts());
        verify(pinPort).update(pin);
    }

    @Test
    void shouldCountWrongPinAndLockOnFifth() {
        for (int i = 0; i < 4; i++) {
            assertThrows(InvalidPinException.class, () -> service.verifyPin(userId, "000001", null));
        }
        assertThrows(PinLockedException.class, () -> service.verifyPin(userId, "000001", null));

        //even the correct PIN is refused while locked
        assertThrows(PinLockedException.class, () -> service.verifyPin(userId, "281947", null));
    }

    @Test
    void shouldNotVerifyPinThatWasNeverSet() {
        when(pinPort.lock(userId)).thenReturn(Optional.empty());

        assertThrows(PinNotSetException.class, () -> service.verifyPin(userId, "281947", null));
    }

    @Test
    void shouldUseFaceCheckOnlyWhenPinIsCorrect() {
        when(faceCheckPort.use(userId, "token", NOW)).thenReturn(true);

        assertThrows(InvalidPinException.class, () -> service.verifyPin(userId, "000001", "token"));
        verify(faceCheckPort, never()).use(any(), any(), any());

        service.verifyPin(userId, "281947", "token");
        verify(faceCheckPort).use(userId, "token", NOW);
    }

    @Test
    void shouldRejectFaceCheckThatCannotBeUsed() {
        assertThrows(InvalidFaceCheckException.class, () -> service.verifyPin(userId, "281947", "token"));

        //the PIN was correct, so it is not counted as a failure
        assertEquals(0, pin.getFailedAttempts());
    }

    @Test
    void shouldSetFirstPinWithoutCurrentOne() {
        when(pinPort.createIfAbsent(eq(userId), any())).thenReturn(true);

        service.changePin(userId, "539201", null);

        verify(pinPort, never()).update(any());
    }

    @Test
    void shouldChangePinWhenCurrentOneIsCorrect() {
        service.changePin(userId, "539201", "281947");

        assertTrue(encoder.matches("539201", pin.getHash()));
        verify(pinPort).update(pin);
    }

    @Test
    void shouldRequireCurrentPinToChangeIt() {
        assertThrows(CurrentPinRequiredException.class, () -> service.changePin(userId, "539201", null));
    }

    @Test
    void shouldKeepOldPinWhenCurrentOneIsWrong() {
        assertThrows(InvalidPinException.class, () -> service.changePin(userId, "539201", "000001"));

        assertTrue(encoder.matches("281947", pin.getHash()));
        assertEquals(1, pin.getFailedAttempts());
    }

    @Test
    void shouldRejectWeakPin() {
        assertThrows(WeakPinException.class, () -> service.changePin(userId, "123456", null));

        verify(pinPort, never()).createIfAbsent(any(), any());
    }

    @Test
    void shouldRequireProfile() {
        var unknown = UUID.randomUUID();

        assertThrows(NotOnboardedException.class, () -> service.changePin(unknown, "539201", null));
        assertThrows(NotOnboardedException.class, () -> service.verifyPin(unknown, "539201", null));
    }

}
