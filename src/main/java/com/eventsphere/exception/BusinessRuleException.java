package com.eventsphere.exception;

import org.springframework.http.HttpStatus;

/** Well-formed request that violates a business rule (sales closed, limit exceeded, ...). */
public class BusinessRuleException extends ApiException {

    public BusinessRuleException(String code, String message) {
        super(HttpStatus.UNPROCESSABLE_ENTITY, code, message);
    }
}
