package com.dwallet.user.application.domain.model;

import java.time.LocalDate;
import java.util.UUID;

/**
 * @param fullName    trống nghĩa là giữ nguyên
 * @param dateOfBirth trống nghĩa là giữ nguyên
 */
public record ProfileUpdate(UUID userId, String fullName, LocalDate dateOfBirth) {

}
