package com.chatapp.exception;

/**
 * A requested resource (user, room, message) does not exist -> 404.
 */
public class NotFoundException extends RuntimeException {

    public NotFoundException(String message) {
        super(message);
    }
}
