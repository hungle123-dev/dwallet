package com.dwallet.user.application.domain.model;

import java.util.Set;

//PIN dễ đoán: một chữ số lặp lại, dãy tăng hoặc giảm, hoặc nằm trong danh sách hay gặp
public final class WeakPin {

    private static final Set<String> COMMON = Set.of(
            "101010", "112233", "121212", "123123", "131313", "147258", "159753", "258369", "520520", "696969");

    private static final String ASCENDING = "01234567890123456789";

    private static final String DESCENDING = "98765432109876543210";

    private WeakPin() {
    }

    public static boolean matches(String pin) {
        return pin.chars().distinct().count() == 1
                || ASCENDING.contains(pin)
                || DESCENDING.contains(pin)
                || COMMON.contains(pin);
    }

}
