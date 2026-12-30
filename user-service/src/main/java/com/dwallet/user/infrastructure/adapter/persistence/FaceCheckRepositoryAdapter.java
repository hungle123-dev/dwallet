package com.dwallet.user.infrastructure.adapter.persistence;

import com.dwallet.user.application.domain.model.FaceCheck;
import com.dwallet.user.application.port.FaceCheckRepositoryPort;
import lombok.AllArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

//hai câu lệnh trên một bảng, không cần entity
@Component
@AllArgsConstructor
public class FaceCheckRepositoryAdapter implements FaceCheckRepositoryPort {

    private final JdbcClient jdbcClient;

    private final KeyedHash hash;

    @Override
    public void save(UUID userId, FaceCheck faceCheck) {
        jdbcClient.sql("""
                        INSERT INTO face_checks (user_id, token_hash, expires_at)
                        VALUES (:userId, :tokenHash, :expiresAt)
                        ON CONFLICT (user_id) DO UPDATE
                        SET token_hash = excluded.token_hash, expires_at = excluded.expires_at
                        """)
                .param("userId", userId)
                .param("tokenHash", hash.of(faceCheck.token()))
                .param("expiresAt", Timestamp.from(faceCheck.expiresAt()))
                .update();
    }

    @Override
    public boolean use(UUID userId, String token, Instant now) {
        return jdbcClient.sql("""
                        DELETE FROM face_checks
                        WHERE user_id = :userId AND token_hash = :tokenHash AND expires_at > :now
                        """)
                .param("userId", userId)
                .param("tokenHash", hash.of(token))
                .param("now", Timestamp.from(now))
                .update() == 1;
    }

}
