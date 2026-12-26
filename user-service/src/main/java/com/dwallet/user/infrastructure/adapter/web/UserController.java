package com.dwallet.user.infrastructure.adapter.web;

import com.dwallet.user.api.UsersApi;
import com.dwallet.user.api.model.PinChangeDTO;
import com.dwallet.user.api.model.ProfileUpdateDTO;
import com.dwallet.user.api.model.UserDTO;
import lombok.AllArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.http.HttpStatus.CREATED;
import static org.springframework.http.HttpStatus.OK;

@RestController
@AllArgsConstructor
public class UserController implements UsersApi {

    private final UserWebAdapter adapter;

    private final PinWebAdapter pinAdapter;

    @Override
    public ResponseEntity<UserDTO> getMyProfile() {
        return ResponseEntity.ok(adapter.getMyProfile());
    }

    @Override
    public ResponseEntity<UserDTO> updateMyProfile(ProfileUpdateDTO request) {
        return ResponseEntity.ok(adapter.updateMyProfile(request));
    }

    @Override
    public ResponseEntity<Void> changeMyPin(PinChangeDTO request) {
        pinAdapter.changeMyPin(request);
        return ResponseEntity.noContent().build();
    }

    @Override
    public ResponseEntity<UserDTO> onboard() {
        var result = adapter.onboard();
        return ResponseEntity
                .status(result.created() ? CREATED : OK)
                .body(adapter.toDTO(result.user()));
    }

}
