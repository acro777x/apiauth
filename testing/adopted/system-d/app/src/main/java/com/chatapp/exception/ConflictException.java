package com.chatapp.exception;

/**
 * The request conflicts with current state: duplicate email/username at registration,
 * or a user who is already a member of a room being added again -> 409.
 */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
