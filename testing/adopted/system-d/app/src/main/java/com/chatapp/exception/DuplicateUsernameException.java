package com.chatapp.exception;

public class DuplicateUsernameException extends ConflictException {

    public DuplicateUsernameException(String username) {
        super("Username '" + username + "' is already taken");
    }
}
