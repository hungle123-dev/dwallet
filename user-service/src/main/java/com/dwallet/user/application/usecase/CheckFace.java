package com.dwallet.user.application.usecase;

import com.dwallet.user.application.domain.model.FaceCheck;

import java.util.UUID;

public interface CheckFace {

    //mã mới thay cho mã cũ của user này
    FaceCheck checkFace(UUID userId, String faceSample);

}
