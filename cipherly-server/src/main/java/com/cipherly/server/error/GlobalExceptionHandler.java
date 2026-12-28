package com.cipherly.server.error;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Turns exceptions into JSON error responses (RFC 9457 "problem details"), so controllers
 * never need try/catch. Spring's base class already handles its own errors, such as bad JSON.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    @ExceptionHandler(CipherlyException.class)
    public ProblemDetail handleCipherlyException(CipherlyException exception) {
        return ProblemDetail.forStatusAndDetail(statusOf(exception), exception.getMessage());
    }

    /** Two requests raced past our duplicate checks and the database's unique constraint caught it. */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ProblemDetail handleDataIntegrityViolation(DataIntegrityViolationException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "The request conflicts with existing data");
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException exception, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Validation failed");
        problem.setProperty("errors", fieldErrorsOf(exception));
        return ResponseEntity.badRequest().body(problem);
    }

    private static Map<String, String> fieldErrorsOf(MethodArgumentNotValidException exception) {
        Map<String, String> errors = new LinkedHashMap<>();
        for (FieldError error : exception.getBindingResult().getFieldErrors()) {
            errors.putIfAbsent(error.getField(), error.getDefaultMessage());
        }
        return errors;
    }

    private static HttpStatus statusOf(CipherlyException exception) {
        return switch (exception) {
            case NotFoundException e -> HttpStatus.NOT_FOUND;
            case ConflictException e -> HttpStatus.CONFLICT;
            case ForbiddenException e -> HttpStatus.FORBIDDEN;
            case AuthenticationFailedException e -> HttpStatus.UNAUTHORIZED;
            case BusinessRuleException e -> HttpStatus.UNPROCESSABLE_CONTENT;
            case RateLimitExceededException e -> HttpStatus.TOO_MANY_REQUESTS;
        };
    }
}
