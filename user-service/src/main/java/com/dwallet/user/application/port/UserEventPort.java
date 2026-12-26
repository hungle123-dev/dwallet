package com.dwallet.user.application.port;

import java.util.UUID;

public interface UserEventPort {

    //gửi đi sau khi transaction hiện tại commit
    void userRegistered(UUID userId);

}
