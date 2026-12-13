package com.chatapp.service;

import com.chatapp.dto.request.CreateGroupRoomRequest;
import com.chatapp.dto.response.RoomResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface RoomService {

    RoomResponse createGroupRoom(Long callerId, CreateGroupRoomRequest request);

    RoomResponse getOrCreateDirectRoom(Long callerId, Long otherUserId);

    Page<RoomResponse> listRoomsForUser(Long callerId, Pageable pageable);

    RoomResponse getRoomDetail(Long callerId, Long roomId);

    RoomResponse addParticipant(Long callerId, Long roomId, Long userId);

    /**
     * Throws {@code NotFoundException} if the room doesn't exist, {@code ForbiddenException}
     * if {@code userId} isn't a member. Shared by the REST message-history endpoint and
     * (indirectly, via room-existence + membership checks mirrored in
     * {@code MessageServiceImpl}) the WebSocket send/subscribe path.
     */
    void assertMembership(Long roomId, Long userId);
}
