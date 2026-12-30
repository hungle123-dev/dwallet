package com.dwallet.user.application.domain.model;

import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Hồ sơ KYC đang chờ duyệt.
 */
public record KycSubmission(UUID id, UUID userId, String fullName, String idNumber) {

    private static final Pattern ID_NUMBER = Pattern.compile("[0-9]{12}");

    public boolean hasValidIdNumber() {
        return ID_NUMBER.matcher(idNumber).matches();
    }

    //không in số CCCD
    @Override
    public String toString() {
        return "KYC submission " + id;
    }

}
