package com.dwallet.common.exception;

import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.FORBIDDEN;
import static org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR;
import static org.springframework.http.HttpStatus.LOCKED;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;
import static org.springframework.http.HttpStatus.UNPROCESSABLE_CONTENT;

@Slf4j
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    @ExceptionHandler(BusinessException.class)
    public ProblemDetail handleBusinessException(BusinessException exception) {
        var status = switch (exception.getType()) {
            case INVALID -> BAD_REQUEST;
            case REJECTED -> UNPROCESSABLE_CONTENT;
            case NOT_FOUND -> NOT_FOUND;
            case CONFLICT -> CONFLICT;
            case LOCKED -> LOCKED;
            case UNAVAILABLE -> SERVICE_UNAVAILABLE;
        };
        if (status == SERVICE_UNAVAILABLE) {
            log.warn("Dependency is unavailable: {}", String.valueOf(exception.getCause()));
        }
        var problem = problem(status, exception.getCode(), exception.getMessage());
        exception.getProperties().forEach(problem::setProperty);
        return problem;
    }

    @ExceptionHandler(AuthenticationException.class)
    public ProblemDetail handleUnauthenticated() {
        return problem(UNAUTHORIZED, "UNAUTHENTICATED", "Access token is missing or invalid");
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ProblemDetail handleAccessDenied() {
        return problem(FORBIDDEN, "ACCESS_DENIED", "You are not allowed to do this");
    }

    //chờ khóa quá lâu, mất kết nối database, hoặc Keycloak hay service khác không trả lời:
    //bên gọi gửi lại đúng lệnh này, không sợ ghi hai lần
    @ExceptionHandler({
            TransientDataAccessException.class,
            DataAccessResourceFailureException.class,
            CannotCreateTransactionException.class,
            ResourceAccessException.class,
            AuthenticationServiceException.class
    })
    public ProblemDetail handleUnavailable(Exception exception) {
        log.warn("Dependency is busy or unavailable: {}", exception.getMessage());
        return problem(SERVICE_UNAVAILABLE, "DEPENDENCY_UNAVAILABLE", "Service is busy, please try again");
    }

    @ExceptionHandler(Exception.class)
    public ProblemDetail handleUnexpected(Exception exception) {
        log.error("Unexpected error", exception);
        return problem(INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "Unexpected error");
    }

    //các lỗi do Spring phát hiện (sai JSON, sai đường dẫn, sai method...) chỉ thiếu "code"
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception exception, Object body, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        var response = super.handleExceptionInternal(exception, body, headers, status, request);
        if (response != null && response.getBody() instanceof ProblemDetail problem) {
            problem.setProperty("code", codeOf(status));
        }
        return response;
    }

    private String codeOf(HttpStatusCode status) {
        return switch (status.value()) {
            case 401 -> "UNAUTHENTICATED";
            case 404 -> "RESOURCE_NOT_FOUND";
            case 405, 406, 415 -> "REQUEST_NOT_SUPPORTED";
            default -> status.is4xxClientError() ? "VALIDATION_ERROR" : "INTERNAL_ERROR";
        };
    }

    private ProblemDetail problem(HttpStatus status, String code, String detail) {
        var problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setProperty("code", code);
        return problem;
    }

}
