package com.dwallet.simulator.infrastructure.adapter.web;

import com.dwallet.simulator.application.exception.ReferenceReusedException;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import static org.springframework.http.HttpStatus.CONFLICT;

//các lỗi khác đã có Spring trả lời (spring.mvc.problemdetails)
@RestControllerAdvice
public class ReferenceExceptionHandler {

    @ExceptionHandler(ReferenceReusedException.class)
    public ProblemDetail handleReferenceReused(ReferenceReusedException exception) {
        return ProblemDetail.forStatusAndDetail(CONFLICT, exception.getMessage());
    }

}
