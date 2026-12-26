package com.dwallet.user.infrastructure.adapter.web;

import com.dwallet.common.security.CurrentUser;
import com.dwallet.user.api.model.ProfileUpdateDTO;
import com.dwallet.user.api.model.RecipientDTO;
import com.dwallet.user.api.model.UserDTO;
import com.dwallet.user.api.model.UserSummaryDTO;
import com.dwallet.user.application.domain.model.NewUser;
import com.dwallet.user.application.domain.model.OnboardingResult;
import com.dwallet.user.application.domain.model.ProfileUpdate;
import com.dwallet.user.application.domain.model.User;
import com.dwallet.user.application.domain.model.UserSummary;
import com.dwallet.user.application.port.UserWebPort;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
@AllArgsConstructor
public class UserWebAdapter {

    private final UserWebPort port;

    private final CurrentUser currentUser;

    public UserDTO getMyProfile() {
        return toDTO(port.read(currentUser.id()));
    }

    public UserDTO updateMyProfile(ProfileUpdateDTO request) {
        return toDTO(port.update(new ProfileUpdate(
                currentUser.id(), request.getFullName(), request.getDateOfBirth())));
    }

    //người dùng chỉ được biết tên đã che, không được biết id hay mức KYC của người khác
    public Optional<RecipientDTO> lookUp(String phoneNumber) {
        return port.findByPhoneNumber(phoneNumber)
                .map(user -> new RecipientDTO().maskedName(user.maskedName()));
    }

    public Optional<UserSummaryDTO> findForService(String phoneNumber) {
        return port.findByPhoneNumber(phoneNumber).map(UserSummaryMapper::toDTO);
    }

    public OnboardingResult onboard() {
        return port.onboard(new NewUser(
                currentUser.id(),
                currentUser.claim("email"),
                currentUser.claim("phone_number"),
                currentUser.claim("name")));
    }

    public UserDTO toDTO(User user) {
        return new UserDTO()
                .id(user.getId())
                .email(user.getEmail())
                .phoneNumber(user.getPhoneNumber())
                .fullName(user.getFullName())
                .dateOfBirth(user.getDateOfBirth())
                .kycStatus(user.getKycStatus().name());
    }

}
