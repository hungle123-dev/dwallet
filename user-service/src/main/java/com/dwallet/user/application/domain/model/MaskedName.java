package com.dwallet.user.application.domain.model;

import java.util.ArrayList;
import java.util.List;

/**
 * Tên đã che, đủ để người chuyển tiền nhận ra người nhận: "Nguyễn Văn An" thành "Nguyễn V*** An".
 * Tên chỉ có hai từ thì che từ sau, để không lộ cả họ tên.
 */
public final class MaskedName {

    private static final String MASK = "***";

    private MaskedName() {
    }

    public static String of(String fullName) {
        if (fullName == null || fullName.isBlank()) {
            return MASK;
        }
        var words = fullName.strip().split("\\s+");
        var masked = new ArrayList<>(List.of(words));
        if (words.length < 3) {
            masked.set(words.length - 1, mask(words[words.length - 1]));
        }
        for (int i = 1; i < words.length - 1; i++) {
            masked.set(i, mask(words[i]));
        }
        return String.join(" ", masked);
    }

    //lấy theo code point để không cắt đôi ký tự
    private static String mask(String word) {
        return word.substring(0, word.offsetByCodePoints(0, 1)) + MASK;
    }

}
