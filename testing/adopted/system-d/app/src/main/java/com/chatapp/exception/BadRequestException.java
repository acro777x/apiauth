package com.chatapp.exception;

/**
 * An otherwise well-formed request is semantically invalid: a referenced participant
 * user id doesn't exist, a direct-room target is the caller's own id, or an attempt to
 * add a participant to a fixed-size DIRECT room -> 400.
 */
public class BadRequestException extends RuntimeException {

    public BadRequestException(String message) {
        super(message);
    }
}
