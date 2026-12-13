package com.chatapp.exception;

/**
 * The caller is authenticated but is not a member of the room they're trying to view,
 * message, or add a participant to -> 403. Deliberately distinct from
 * {@link NotFoundException} so a caller (and tests) can tell "this room doesn't exist"
 * apart from "this room exists but you're not in it" -- mirrors the ownership-403
 * convention already used in {@code ecommerce-backend}/{@code job-board-platform}.
 */
public class ForbiddenException extends RuntimeException {

    public ForbiddenException(String message) {
        super(message);
    }
}
