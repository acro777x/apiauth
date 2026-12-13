package com.chatapp.entity;

/**
 * {@code DIRECT} rooms always have exactly two members and are created lazily/
 * idempotently via {@code POST /api/rooms/direct/{userId}} -- they are never
 * extensible (participants can't be added to one after creation). {@code GROUP} rooms
 * have a required {@code name}, start with the creator plus whichever participants were
 * supplied, and can have members added later.
 */
public enum ChatRoomType {
    DIRECT,
    GROUP
}
