package com.smartlb.smartlb_ai.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
public class NoEligibleBackendException extends RuntimeException {
    public NoEligibleBackendException(String message) {
        super(message);
    }
}
