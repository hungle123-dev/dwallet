package com.dwallet.user.infrastructure.adapter.web;

import com.dwallet.user.api.UsersApi;
import com.dwallet.user.api.model.FaceCheckDTO;
import com.dwallet.user.api.model.FaceCheckRequestDTO;
import com.dwallet.user.api.model.KycRequestDTO;
import com.dwallet.user.api.model.KycResponseDTO;
import com.dwallet.user.api.model.PinChangeDTO;
import com.dwallet.user.api.model.RecipientDTO;
import com.dwallet.user.api.model.ProfileUpdateDTO;
import com.dwallet.user.api.model.UserDTO;
import lombok.AllArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import static org.springframework.http.HttpStatus.CREATED;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.HttpStatus.OK;

@RestController
@AllArgsConstructor
public class UserController implements UsersApi {

    private final UserWebAdapter adapter;

    private final PinWebAdapter pinAdapter;

    private final KycWebAdapter kycAdapter;

    private final FaceCheckWebAdapter faceCheckAdapter;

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
    public ResponseEntity<KycResponseDTO> submitMyKyc(KycRequestDTO request) {
        return ResponseEntity.accepted().body(kycAdapter.submitMyKyc(request));
    }

    @Override
    public ResponseEntity<FaceCheckDTO> checkMyFace(FaceCheckRequestDTO request) {
        return ResponseEntity.status(CREATED).body(faceCheckAdapter.checkMyFace(request.getFaceSample()));
    }

    @Override
    public ResponseEntity<RecipientDTO> lookUp(String phone) {
        return adapter.lookUp(phone)
                .map(ResponseEntity::ok)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "No user has this phone number"));
    }

    @Override
    public ResponseEntity<UserDTO> onboard() {
        var result = adapter.onboard();
        return ResponseEntity
                .status(result.created() ? CREATED : OK)
                .body(adapter.toDTO(result.user()));
    }

}
