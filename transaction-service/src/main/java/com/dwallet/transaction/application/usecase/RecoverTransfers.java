package com.dwallet.transaction.application.usecase;

public interface RecoverTransfers {

    //hỏi lại sổ cái cho những giao dịch chưa biết kết quả
    void recoverStuck();

    //BR-09: Idempotency-Key chỉ có hiệu lực 24 giờ
    void forgetOldIdempotencyKeys();

}
