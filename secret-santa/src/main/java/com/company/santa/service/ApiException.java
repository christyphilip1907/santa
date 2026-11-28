package com.company.santa.service;

import lombok.Getter;
import org.springframework.http.HttpStatus;

/**
 * Base class for business errors. The HTTP status is mapped by the REST exception handler and the
 * message is returned to the client as {"message": "..."}.
 */
@Getter
public class ApiException extends RuntimeException {

    private final HttpStatus status;

    public ApiException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }
}
