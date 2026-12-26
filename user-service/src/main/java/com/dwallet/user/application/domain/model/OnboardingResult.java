package com.dwallet.user.application.domain.model;

/**
 * @param created {@code false} khi hồ sơ đã có từ trước
 */
public record OnboardingResult(User user, boolean created) {
}
