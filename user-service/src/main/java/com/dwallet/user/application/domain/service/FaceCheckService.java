package com.dwallet.user.application.domain.service;

import com.dwallet.user.application.domain.model.FaceCheck;
import com.dwallet.user.application.domain.model.KycStatus;
import com.dwallet.user.application.exception.FaceNotMatchedException;
import com.dwallet.user.application.exception.KycRequiredException;
import com.dwallet.user.application.exception.NotOnboardedException;
import com.dwallet.user.application.port.FaceCheckRepositoryPort;
import com.dwallet.user.application.port.FaceCheckWebPort;
import com.dwallet.user.application.port.KycRepositoryPort;
import com.dwallet.user.application.port.UserRepositoryPort;
import lombok.AllArgsConstructor;
import org.springframework.security.crypto.codec.Hex;
import org.springframework.security.crypto.keygen.KeyGenerators;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.util.UUID;

@Service
@AllArgsConstructor
public class FaceCheckService implements FaceCheckWebPort {

    private static final Duration LIFETIME = Duration.ofMinutes(5);

    private static final int TOKEN_BYTES = 32;

    private final UserRepositoryPort userPort;

    private final KycRepositoryPort kycPort;

    private final FaceCheckRepositoryPort faceCheckPort;

    private final Clock clock;

    @Override
    @Transactional
    public FaceCheck checkFace(UUID userId, String faceSample) {
        var user = userPort.read(userId).orElseThrow(NotOnboardedException::new);
        if (user.getKycStatus() != KycStatus.VERIFIED) {
            throw new KycRequiredException();
        }
        if (!kycPort.isVerifiedFace(userId, faceSample)) {
            throw new FaceNotMatchedException();
        }
        var token = new String(Hex.encode(KeyGenerators.secureRandom(TOKEN_BYTES).generateKey()));
        var faceCheck = new FaceCheck(token, clock.instant().plus(LIFETIME));
        faceCheckPort.save(userId, faceCheck);
        return faceCheck;
    }

}
