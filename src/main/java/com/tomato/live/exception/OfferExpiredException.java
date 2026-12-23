package com.tomato.live.exception;

import org.springframework.http.HttpStatus;

public class OfferExpiredException extends ApiException {
    public OfferExpiredException(String message) {
        super(HttpStatus.GONE, "OFFER_EXPIRED", message);
    }
}
