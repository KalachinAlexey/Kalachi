package ru.kalachi.controller;

import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

@RestControllerAdvice
class DatabaseConstraintHandler {
    private static final Map<String, String> TEXT_ERRORS = Map.of(
        "menu_items_name_length", "Название позиции должно быть не длиннее 100 символов",
        "menu_items_description_length", "Описание позиции должно быть не длиннее 300 символов",
        "customers_display_name_length", "Имя или псевдоним должны быть не длиннее 80 символов"
    );

    @ExceptionHandler(DataIntegrityViolationException.class)
    ProblemDetail constraint(DataIntegrityViolationException exception) {
        for (Throwable cause = exception.getCause(); cause != null; cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException violation && violation.getConstraintName() != null) {
                String detail = TEXT_ERRORS.get(violation.getConstraintName());
                if (detail != null) {
                    return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, detail);
                }
            }
        }
        throw exception;
    }
}
