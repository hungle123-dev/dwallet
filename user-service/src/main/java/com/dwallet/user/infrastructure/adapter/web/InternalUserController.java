package com.dwallet.user.infrastructure.adapter.web;

import com.dwallet.user.api.InternalUsersApi;
import com.dwallet.user.api.model.PinVerificationDTO;
import com.dwallet.user.api.model.UserSummaryDTO;
import lombok.AllArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

import static org.springframework.http.HttpStatus.NOT_FOUND;

@RestController
@AllArgsConstructor
public class InternalUserController implements InternalUsersApi {

    private final PinWebAdapter pinAdapter;

    private final UserWebAdapter userAdapter;

    @Override
    public ResponseEntity<UserSummaryDTO> findUser(String phone) {
        return userAdapter.findForService(phone)
                .map(ResponseEntity::ok)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "No user has this phone number"));
    }

    @Override
    public ResponseEntity<UserSummaryDTO> verifyPin(UUID id, PinVerificationDTO request) {
        return ResponseEntity.ok(pinAdapter.verifyPin(id, request.getPin()));
    }

}
