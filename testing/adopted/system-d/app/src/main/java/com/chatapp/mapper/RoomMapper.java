package com.chatapp.mapper;

import com.chatapp.dto.response.RoomResponse;
import com.chatapp.entity.ChatRoom;
import com.chatapp.entity.RoomMembership;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class RoomMapper {

    private final UserMapper userMapper;

    public RoomMapper(UserMapper userMapper) {
        this.userMapper = userMapper;
    }

    public RoomResponse toResponse(ChatRoom room, List<RoomMembership> memberships) {
        return new RoomResponse(
                room.getId(),
                room.getName(),
                room.getType(),
                room.getCreatedAt(),
                memberships.stream().map(m -> userMapper.toSummary(m.getUser())).toList()
        );
    }
}
