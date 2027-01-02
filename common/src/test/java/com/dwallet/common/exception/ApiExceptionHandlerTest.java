package com.dwallet.common.exception;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ApiExceptionHandlerTest {

    static List<Exception> shouldAskToTryAgainWhenDependencyIsUnavailable() {
        return List.of(
                new CannotAcquireLockException("secret"),
                new DataAccessResourceFailureException("secret"),
                new CannotCreateTransactionException("secret"),
                new ResourceAccessException("secret"));
    }

    @ParameterizedTest
    @MethodSource
    void shouldAskToTryAgainWhenDependencyIsUnavailable(Exception exception) {
        assertProblem(exception, HttpStatus.SERVICE_UNAVAILABLE, "DEPENDENCY_UNAVAILABLE");
    }

    @ParameterizedTest
    @CsvSource({
            "INVALID, BAD_REQUEST",
            "REJECTED, UNPROCESSABLE_CONTENT",
            "NOT_FOUND, NOT_FOUND",
            "CONFLICT, CONFLICT",
            "LOCKED, LOCKED",
            "UNAVAILABLE, SERVICE_UNAVAILABLE"
    })
    void shouldReturnCodeOfBusinessException(ErrorType type, HttpStatus status) {
        assertProblem(new BusinessException(type, "SOME_CODE", "message") { }, status, "SOME_CODE");
    }

    @Test
    void shouldReturnExtraPropertiesOfBusinessException() {
        var exception = new BusinessException(ErrorType.REJECTED, "SOME_CODE", "message",
                Map.of("remainingAttempts", 2)) { };
        var mvc = MockMvcTester.of(List.of(new FailingController(exception)),
                builder -> builder.setControllerAdvice(new ApiExceptionHandler()).build());

        assertThat(mvc.get().uri("/").exchange())
                .bodyJson().extractingPath("$.remainingAttempts").isEqualTo(2);
    }

    @ParameterizedTest
    @CsvSource({
            "BAD_REQUEST, VALIDATION_ERROR",
            "UNAUTHORIZED, UNAUTHENTICATED",
            "NOT_FOUND, RESOURCE_NOT_FOUND"
    })
    void shouldAddCodeToErrorWithStatus(HttpStatus status, String code) {
        assertProblem(new ResponseStatusException(status), status, code);
    }

    @Test
    void shouldHideDetailsOfUnexpectedError() {
        assertProblem(new IllegalStateException("secret"), HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR");
    }

    private void assertProblem(Exception exception, HttpStatus status, String code) {
        //given endpoint that fails
        var mvc = MockMvcTester.of(List.of(new FailingController(exception)),
                builder -> builder.setControllerAdvice(new ApiExceptionHandler()).build());

        //when it is called
        var result = mvc.get().uri("/").exchange();

        //then caller gets the code but no internal details
        assertThat(result).hasStatus(status);
        assertThat(result).bodyJson().extractingPath("$.code").isEqualTo(code);
        assertThat(result).bodyText().doesNotContain("secret");
    }

    @RestController
    record FailingController(Exception exception) {

        @GetMapping("/")
        ProblemDetail fail() throws Exception {
            throw exception;
        }

    }

}
