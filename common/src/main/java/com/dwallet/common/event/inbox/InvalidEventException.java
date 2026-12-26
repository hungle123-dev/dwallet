package com.dwallet.common.event.inbox;

//message sai khuôn: đọc lại bao nhiêu lần cũng vậy, nên vào thẳng DLT
public class InvalidEventException extends RuntimeException {

    public InvalidEventException(String message) {
        super(message);
    }

    public InvalidEventException(String message, Throwable cause) {
        super(message, cause);
    }

}
