package com.dwallet.user.application.usecase;

import com.dwallet.user.application.domain.model.KycApplication;
import com.dwallet.user.application.domain.model.User;

public interface SubmitKyc {

    //bị từ chối thì được nộp lại
    User submit(KycApplication application);

}
