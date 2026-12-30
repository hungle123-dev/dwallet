package com.dwallet.user.infrastructure.adapter.web;

import com.dwallet.common.security.CurrentUser;
import com.dwallet.user.api.model.PinChangeDTO;
import com.dwallet.user.api.model.PinVerificationDTO;
import com.dwallet.user.api.model.UserSummaryDTO;
import com.dwallet.user.application.port.PinWebPort;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
@AllArgsConstructor
public class PinWebAdapter {

    private final PinWebPort port;

    private final CurrentUser currentUser;

    public void changeMyPin(PinChangeDTO request) {
        port.changePin(currentUser.id(), request.getPin(), request.getCurrentPin());
    }

    public UserSummaryDTO verifyPin(UUID userId, PinVerificationDTO request) {
        return UserSummaryMapper.toDTO(port.verifyPin(userId, request.getPin(), request.getFaceCheckToken()));
    }

}
