package com.dwallet.user.infrastructure.adapter.web;

import com.dwallet.common.security.CurrentUser;
import com.dwallet.user.api.model.FaceCheckDTO;
import com.dwallet.user.application.port.FaceCheckWebPort;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;

import static java.time.ZoneOffset.UTC;

@Component
@AllArgsConstructor
public class FaceCheckWebAdapter {

    private final FaceCheckWebPort port;

    private final CurrentUser currentUser;

    public FaceCheckDTO checkMyFace(String faceSample) {
        var faceCheck = port.checkFace(currentUser.id(), faceSample);
        return new FaceCheckDTO()
                .faceCheckToken(faceCheck.token())
                .expiresAt(faceCheck.expiresAt().atOffset(UTC));
    }

}
