package com.dwallet.common.exception;

public enum ErrorType {

    //dữ liệu gửi lên không hợp lệ
    INVALID,

    //vi phạm quy tắc nghiệp vụ
    REJECTED,

    NOT_FOUND,

    //xung đột với dữ liệu hoặc trạng thái đang có
    CONFLICT,

    //tạm khóa, chưa cho thử tiếp
    LOCKED,

    //service khác chưa trả lời được, gửi lại được
    UNAVAILABLE

}
