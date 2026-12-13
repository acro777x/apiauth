package com.chatapp.service;

import com.chatapp.dto.response.MessageResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface MessageService {

    /**
     * Persists a new message in {@code roomId} sent by {@code senderId}, after
     * confirming the room exists and the sender is a member. This membership check is
     * performed here -- independently of the WebSocket interceptor's own check -- so
     * this method is safe to call from anywhere (defense in depth, same pattern used
     * for ownership checks in the sibling portfolio projects).
     */
    MessageResponse sendMessage(Long roomId, Long senderId, String content);

    Page<MessageResponse> getMessageHistory(Long callerId, Long roomId, Pageable pageable);
}
