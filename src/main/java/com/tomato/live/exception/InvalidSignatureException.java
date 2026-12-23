package com.tomato.live.exception;

import org.springframework.http.HttpStatus;

public class InvalidSignatureException extends ApiException {
    public InvalidSignatureException(String message) {
        super(HttpStatus.UNAUTHORIZED, "INVALID_SIGNATURE", message);
    }
}
