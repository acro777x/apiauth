package com.chatapp.service.impl;

import com.chatapp.dto.request.CreateGroupRoomRequest;
import com.chatapp.dto.response.RoomResponse;
import com.chatapp.entity.ChatRoom;
import com.chatapp.entity.ChatRoomType;
import com.chatapp.entity.RoomMembership;
import com.chatapp.entity.User;
import com.chatapp.exception.BadRequestException;
import com.chatapp.exception.DuplicateMembershipException;
import com.chatapp.exception.ForbiddenException;
import com.chatapp.exception.NotFoundException;
import com.chatapp.mapper.RoomMapper;
import com.chatapp.repository.ChatRoomRepository;
import com.chatapp.repository.RoomMembershipRepository;
import com.chatapp.repository.UserRepository;
import com.chatapp.service.RoomService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Room creation/lookup and membership management. Ownership/membership can't be
 * expressed as a Spring Security route rule (it depends on row-level data), so -- same
 * convention as {@code ecommerce-backend}/{@code job-board-platform} -- it's enforced
 * here in the service layer, throwing {@link ForbiddenException} (403) or
 * {@link NotFoundException} (404) as appropriate.
 */
@Service
public class RoomServiceImpl implements RoomService {

    private final ChatRoomRepository chatRoomRepository;
    private final RoomMembershipRepository roomMembershipRepository;
    private final UserRepository userRepository;
    private final RoomMapper roomMapper;

    public RoomServiceImpl(ChatRoomRepository chatRoomRepository,
                            RoomMembershipRepository roomMembershipRepository,
                            UserRepository userRepository,
                            RoomMapper roomMapper) {
        this.chatRoomRepository = chatRoomRepository;
        this.roomMembershipRepository = roomMembershipRepository;
        this.userRepository = userRepository;
        this.roomMapper = roomMapper;
    }

    @Override
    @Transactional
    public RoomResponse createGroupRoom(Long callerId, CreateGroupRoomRequest request) {
        // Dedupe and always include the caller, regardless of whether the caller also
        // listed their own id among participantUserIds.
        Set<Long> memberIds = new LinkedHashSet<>();
        memberIds.add(callerId);
        memberIds.addAll(request.getParticipantUserIds());

        for (Long userId : memberIds) {
            if (!userRepository.existsById(userId)) {
                throw new BadRequestException("No user found with id: " + userId);
            }
        }

        ChatRoom room = new ChatRoom(request.getName(), ChatRoomType.GROUP);
        room = chatRoomRepository.save(room);
        ChatRoom savedRoom = room;

        List<RoomMembership> memberships = memberIds.stream()
                .map(userId -> new RoomMembership(savedRoom, userRepository.getReferenceById(userId)))
                .toList();
        roomMembershipRepository.saveAll(memberships);

        return roomMapper.toResponse(room, roomMembershipRepository.findByRoom_Id(room.getId()));
    }

    @Override
    @Transactional
    public RoomResponse getOrCreateDirectRoom(Long callerId, Long otherUserId) {
        if (callerId.equals(otherUserId)) {
            throw new BadRequestException("Cannot create a direct room with yourself");
        }
        User otherUser = userRepository.findById(otherUserId)
                .orElseThrow(() -> new NotFoundException("No user found with id: " + otherUserId));

        ChatRoom existing = chatRoomRepository.findDirectRoomBetween(callerId, otherUserId).orElse(null);
        if (existing != null) {
            return roomMapper.toResponse(existing, roomMembershipRepository.findByRoom_Id(existing.getId()));
        }

        User caller = userRepository.findById(callerId)
                .orElseThrow(() -> new NotFoundException("No user found with id: " + callerId));

        ChatRoom room = new ChatRoom(null, ChatRoomType.DIRECT);
        room = chatRoomRepository.save(room);
        roomMembershipRepository.saveAll(List.of(
                new RoomMembership(room, caller),
                new RoomMembership(room, otherUser)
        ));

        return roomMapper.toResponse(room, roomMembershipRepository.findByRoom_Id(room.getId()));
    }

    @Override
    @Transactional(readOnly = true)
    public Page<RoomResponse> listRoomsForUser(Long callerId, Pageable pageable) {
        Page<ChatRoom> rooms = roomMembershipRepository.findRoomsForUser(callerId, pageable);
        return rooms.map(room -> roomMapper.toResponse(room, roomMembershipRepository.findByRoom_Id(room.getId())));
    }

    @Override
    @Transactional(readOnly = true)
    public RoomResponse getRoomDetail(Long callerId, Long roomId) {
        ChatRoom room = requireRoom(roomId);
        assertMembership(roomId, callerId);
        return roomMapper.toResponse(room, roomMembershipRepository.findByRoom_Id(roomId));
    }

    @Override
    @Transactional
    public RoomResponse addParticipant(Long callerId, Long roomId, Long userId) {
        ChatRoom room = requireRoom(roomId);
        assertMembership(roomId, callerId);

        if (room.getType() == ChatRoomType.DIRECT) {
            throw new BadRequestException("Cannot add participants to a DIRECT room -- it is fixed at 2 members");
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("No user found with id: " + userId));

        if (roomMembershipRepository.existsByRoom_IdAndUser_Id(roomId, userId)) {
            throw new DuplicateMembershipException(userId, roomId);
        }

        roomMembershipRepository.save(new RoomMembership(room, user));
        return roomMapper.toResponse(room, roomMembershipRepository.findByRoom_Id(roomId));
    }

    @Override
    public void assertMembership(Long roomId, Long userId) {
        if (!roomMembershipRepository.existsByRoom_IdAndUser_Id(roomId, userId)) {
            throw new ForbiddenException("You are not a member of room " + roomId);
        }
    }

    private ChatRoom requireRoom(Long roomId) {
        return chatRoomRepository.findById(roomId)
                .orElseThrow(() -> new NotFoundException("No room found with id: " + roomId));
    }
}
