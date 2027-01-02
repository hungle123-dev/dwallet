-- Không còn xác thực khuôn mặt. Giữ index uq_kyc_submissions_verified: mỗi user vẫn chỉ có một hồ sơ đã duyệt.
DROP TABLE face_checks;
ALTER TABLE kyc_submissions DROP COLUMN face_hash;
