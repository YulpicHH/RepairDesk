package ru.repair.workshop.adapter.web;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import ru.repair.workshop.domain.WorkshopException;

@RestControllerAdvice
class ProblemHandler {
    @ExceptionHandler(WorkshopException.class)
    ProblemDetail handleWorkshopError(WorkshopException error) {
        HttpStatus status = switch (error.code()) {
            case INVALID_REQUEST -> HttpStatus.BAD_REQUEST;
            case TICKET_NOT_FOUND, TECHNICIAN_NOT_FOUND -> HttpStatus.NOT_FOUND;
            case INVALID_TRANSITION -> HttpStatus.CONFLICT;
        };
        return problem(status, error.code().name(), error.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail handleValidationError(MethodArgumentNotValidException error) {
        String detail = error.getBindingResult().getFieldErrors().stream()
                .map(field -> field.getField() + " " + field.getDefaultMessage())
                .findFirst()
                .orElse("The request failed validation.");
        return problem(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", detail);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ProblemDetail handleUnreadableBody() {
        return problem(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", "The JSON body is missing or invalid.");
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ProblemDetail handleInvalidParameter(MethodArgumentTypeMismatchException error) {
        return problem(HttpStatus.BAD_REQUEST, "INVALID_REQUEST",
                "Invalid value for " + error.getName() + ".");
    }

    static ProblemDetail problem(HttpStatus status, String code, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setProperty("code", code);
        return problem;
    }
}
