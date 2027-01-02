package com.dwallet.user.application.domain.service;

import com.dwallet.common.time.VietnamDays;
import com.dwallet.user.application.domain.model.KycStatus;
import com.dwallet.user.application.domain.model.NewUser;
import com.dwallet.user.application.domain.model.OnboardingResult;
import com.dwallet.user.application.domain.model.ProfileUpdate;
import com.dwallet.user.application.domain.model.User;
import com.dwallet.user.application.domain.model.UserSummary;
import com.dwallet.user.application.exception.InvalidDateOfBirthException;
import com.dwallet.user.application.exception.NameVerifiedException;
import com.dwallet.user.application.exception.NotOnboardedException;
import com.dwallet.user.application.port.UserEventPort;
import com.dwallet.user.application.port.UserRepositoryPort;
import com.dwallet.user.application.port.UserWebPort;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

@Service
@AllArgsConstructor
public class UserService implements UserWebPort {

    private static final LocalDate EARLIEST_BIRTHDAY = LocalDate.of(1900, 1, 1);

    private final UserRepositoryPort port;

    private final UserEventPort eventPort;

    private final Clock clock;

    @Override
    public User read(UUID id) {
        return port.read(id).orElseThrow(NotOnboardedException::new);
    }

    @Override
    public Optional<UserSummary> findByPhoneNumber(String phoneNumber) {
        return port.readByPhoneNumber(phoneNumber).map(UserSummary::of);
    }

    @Override
    @Transactional
    public OnboardingResult onboard(NewUser newUser) {
        var created = port.createIfAbsent(newUser);
        if (created) {
            eventPort.userRegistered(newUser.id());
        }
        return new OnboardingResult(read(newUser.id()), created);
    }

    @Override
    @Transactional
    public User update(ProfileUpdate update) {
        var dateOfBirth = update.dateOfBirth();
        var today = LocalDate.ofInstant(clock.instant(), VietnamDays.ZONE);
        if (dateOfBirth != null && (dateOfBirth.isBefore(EARLIEST_BIRTHDAY) || !dateOfBirth.isBefore(today))) {
            throw new InvalidDateOfBirthException();
        }
        //khóa trước khi xem trạng thái, để tên vừa được duyệt không bị lần sửa này ghi đè
        var user = port.lock(update.userId()).orElseThrow(NotOnboardedException::new);
        if (update.fullName() != null && user.getKycStatus() == KycStatus.VERIFIED) {
            throw new NameVerifiedException();
        }
        port.update(update);
        return read(update.userId());
    }

}
