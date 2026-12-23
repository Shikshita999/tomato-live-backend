package com.tomato.live.exception;

import org.springframework.http.HttpStatus;

public class InvalidStateTransitionException extends ApiException {
    public InvalidStateTransitionException(String message) {
        super(HttpStatus.BAD_REQUEST, "INVALID_STATE_TRANSITION", message);
    }
}
