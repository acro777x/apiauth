package com.chatapp.exception;

public class DuplicateMembershipException extends ConflictException {

    public DuplicateMembershipException(Long userId, Long roomId) {
        super("User " + userId + " is already a member of room " + roomId);
    }
}
