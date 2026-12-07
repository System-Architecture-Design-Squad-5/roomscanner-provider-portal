package com.roomscanner.pp.gateway.auth;

/** Missing, malformed, expired or revoked access token: the gateway answers 401. */
public class InvalidTokenException extends RuntimeException {

    public InvalidTokenException(String message) {
        super(message);
    }

    public InvalidTokenException(String message, Throwable cause) {
        super(message, cause);
    }
}
