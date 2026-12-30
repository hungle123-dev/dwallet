package com.dwallet.user.application.port;

import com.dwallet.user.application.domain.model.FaceCheck;

import java.time.Instant;
import java.util.UUID;

public interface FaceCheckRepositoryPort {

    //thay cho mã cũ của user này
    void save(UUID userId, FaceCheck faceCheck);

    /**
     * Dùng mã: sau đó mã không còn hiệu lực. Nhiều request cùng lúc thì chỉ một request dùng được.
     *
     * @return {@code false} nếu mã sai, đã hết hạn hoặc đã được dùng
     */
    boolean use(UUID userId, String token, Instant now);

}
