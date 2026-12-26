package com.dwallet.user.infrastructure.adapter.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface UserRepository extends JpaRepository<UserEntity, UUID> {

    boolean existsByPhoneNumber(String phoneNumber);

    //không ghi gì nếu trùng id, email hoặc số điện thoại, kể cả với lệnh đang chạy cùng lúc
    @Modifying
    @Query(nativeQuery = true, value = """
            INSERT INTO users (id, email, phone_number, full_name)
            VALUES (:id, :email, :phoneNumber, :fullName)
            ON CONFLICT DO NOTHING
            """)
    int insertIfAbsent(UUID id, String email, String phoneNumber, String fullName);

}
