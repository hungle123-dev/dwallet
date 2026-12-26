package com.dwallet.user.infrastructure.adapter.web;

import com.dwallet.common.security.CurrentUser;
import com.dwallet.user.api.model.PinChangeDTO;
import com.dwallet.user.api.model.UserSummaryDTO;
import com.dwallet.user.application.domain.model.UserSummary;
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

    public UserSummaryDTO verifyPin(UUID userId, String pin) {
        return toDTO(port.verifyPin(userId, pin));
    }

    private UserSummaryDTO toDTO(UserSummary user) {
        return new UserSummaryDTO()
                .id(user.id())
                .maskedName(user.maskedName())
                .kycStatus(user.kycStatus().name());
    }

}
