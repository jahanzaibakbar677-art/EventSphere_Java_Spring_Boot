package com.eventsphere.exception;

import org.springframework.http.HttpStatus;

/** The request conflicts with the current state of the resource (duplicates, invalid transitions). */
public class ConflictException extends ApiException {

    public ConflictException(String code, String message) {
        super(HttpStatus.CONFLICT, code, message);
    }
}
