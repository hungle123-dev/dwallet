package com.dwallet.user.infrastructure.adapter.web;

import com.dwallet.common.security.CurrentUser;
import com.dwallet.user.api.model.KycRequestDTO;
import com.dwallet.user.api.model.KycResponseDTO;
import com.dwallet.user.application.domain.model.KycApplication;
import com.dwallet.user.application.port.KycWebPort;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@AllArgsConstructor
public class KycWebAdapter {

    private final KycWebPort port;

    private final CurrentUser currentUser;

    public KycResponseDTO submitMyKyc(KycRequestDTO request) {
        var user = port.submit(new KycApplication(
                currentUser.id(), request.getFullName(), request.getIdNumber(), request.getFaceSample()));
        return new KycResponseDTO().kycStatus(user.getKycStatus().name());
    }

}
