package com.dwallet.user.application.port;

import com.dwallet.user.application.domain.model.KycStatus;
import com.dwallet.user.application.domain.model.NewUser;
import com.dwallet.user.application.domain.model.ProfileUpdate;
import com.dwallet.user.application.domain.model.User;

import java.util.Optional;
import java.util.UUID;

public interface UserRepositoryPort {

    Optional<User> read(UUID id);

    /**
     * @return {@code false} nếu user này đã có hồ sơ
     */
    boolean createIfAbsent(NewUser newUser);

    Optional<User> readByPhoneNumber(String phoneNumber);

    //không làm gì nếu user chưa có hồ sơ
    void update(ProfileUpdate update);

    /**
     * Khóa hồ sơ của user cho tới khi transaction kết thúc.
     */
    Optional<User> lock(UUID id);

    void changeKycStatus(UUID id, KycStatus status);

    //tên trên giấy tờ thay cho tên trong hồ sơ
    void verify(UUID id, String fullName);

}
