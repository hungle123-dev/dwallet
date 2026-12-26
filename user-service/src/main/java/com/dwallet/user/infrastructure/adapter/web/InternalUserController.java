package com.dwallet.user.infrastructure.adapter.web;

import com.dwallet.user.api.InternalUsersApi;
import com.dwallet.user.api.model.PinVerificationDTO;
import com.dwallet.user.api.model.UserSummaryDTO;
import lombok.AllArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@AllArgsConstructor
public class InternalUserController implements InternalUsersApi {

    private final PinWebAdapter pinAdapter;

    @Override
    public ResponseEntity<UserSummaryDTO> verifyPin(UUID id, PinVerificationDTO request) {
        return ResponseEntity.ok(pinAdapter.verifyPin(id, request.getPin()));
    }

}
