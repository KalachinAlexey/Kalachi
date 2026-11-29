package ru.kalachi.model.error;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public final class ApiException extends ResponseStatusException {
    ApiException(HttpStatus status, String message) {
        super(status, message);
    }

    public static ApiException invalid(String message) { return new ApiException(HttpStatus.BAD_REQUEST, message); }
    public static ApiException conflict(String message) { return new ApiException(HttpStatus.CONFLICT, message); }
    public static ApiException missing(String message) { return new ApiException(HttpStatus.NOT_FOUND, message); }
    public static ApiException forbidden(String message) { return new ApiException(HttpStatus.FORBIDDEN, message); }
    public static ApiException unauthenticated(String message) { return new ApiException(HttpStatus.UNAUTHORIZED, message); }
}
