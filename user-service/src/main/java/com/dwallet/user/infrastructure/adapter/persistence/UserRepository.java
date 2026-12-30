package com.dwallet.user.infrastructure.adapter.persistence;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface UserRepository extends JpaRepository<UserEntity, UUID> {

    boolean existsByPhoneNumber(String phoneNumber);

    Optional<UserEntity> findByPhoneNumber(String phoneNumber);

    //không ghi gì nếu trùng id, email hoặc số điện thoại, kể cả với lệnh đang chạy cùng lúc
    @Modifying
    @Query(nativeQuery = true, value = """
            INSERT INTO users (id, email, phone_number, full_name)
            VALUES (:id, :email, :phoneNumber, :fullName)
            ON CONFLICT DO NOTHING
            """)
    int insertIfAbsent(UUID id, String email, String phoneNumber, String fullName);

    //một câu lệnh, nên hai lần sửa cùng lúc không ghi đè trường mà lần kia không đụng tới
    @Modifying(clearAutomatically = true)
    @Query(nativeQuery = true, value = """
            UPDATE users
            SET full_name = COALESCE(:fullName, full_name),
                date_of_birth = COALESCE(CAST(:dateOfBirth AS DATE), date_of_birth),
                updated_at = now()
            WHERE id = :id
            """)
    void updateProfile(UUID id, String fullName, LocalDate dateOfBirth);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from UserEntity u where u.id = :id")
    Optional<UserEntity> lock(UUID id);

    //flush để thay đổi đang chờ ghi không mất, clear để lần đọc sau thấy giá trị mới
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(nativeQuery = true, value = """
            UPDATE users
            SET kyc_status = :status, full_name = COALESCE(:fullName, full_name), updated_at = now()
            WHERE id = :id
            """)
    void updateKyc(UUID id, String status, String fullName);

}
