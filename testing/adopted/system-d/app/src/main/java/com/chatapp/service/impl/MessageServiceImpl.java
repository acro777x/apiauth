package com.chatapp.service.impl;

import com.chatapp.dto.response.MessageResponse;
import com.chatapp.entity.ChatRoom;
import com.chatapp.entity.Message;
import com.chatapp.entity.User;
import com.chatapp.exception.BadRequestException;
import com.chatapp.exception.ForbiddenException;
import com.chatapp.exception.NotFoundException;
import com.chatapp.mapper.MessageMapper;
import com.chatapp.repository.ChatRoomRepository;
import com.chatapp.repository.MessageRepository;
import com.chatapp.repository.RoomMembershipRepository;
import com.chatapp.repository.UserRepository;
import com.chatapp.service.MessageService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/**
 * Persists messages and serves paginated history. {@code sendMessage} is the single
 * write path used by both the WebSocket controller ({@code /app/rooms/{roomId}/send})
 * and its unit tests -- it re-validates room existence and sender membership itself
 * rather than trusting the caller, since {@code StompAuthChannelInterceptor} is a
 * WebSocket-only concern and this method has no way of knowing whether it was reached
 * through that path.
 */
@Service
public class MessageServiceImpl implements MessageService {

    private static final int MAX_CONTENT_LENGTH = 2000;

    private final MessageRepository messageRepository;
    private final ChatRoomRepository chatRoomRepository;
    private final RoomMembershipRepository roomMembershipRepository;
    private final UserRepository userRepository;
    private final MessageMapper messageMapper;

    public MessageServiceImpl(MessageRepository messageRepository,
                               ChatRoomRepository chatRoomRepository,
                               RoomMembershipRepository roomMembershipRepository,
                               UserRepository userRepository,
                               MessageMapper messageMapper) {
        this.messageRepository = messageRepository;
        this.chatRoomRepository = chatRoomRepository;
        this.roomMembershipRepository = roomMembershipRepository;
        this.userRepository = userRepository;
        this.messageMapper = messageMapper;
    }

    @Override
    @Transactional
    public MessageResponse sendMessage(Long roomId, Long senderId, String content) {
        if (!StringUtils.hasText(content)) {
            throw new BadRequestException("content is required");
        }
        if (content.length() > MAX_CONTENT_LENGTH) {
            throw new BadRequestException("content must be at most " + MAX_CONTENT_LENGTH + " characters");
        }

        ChatRoom room = chatRoomRepository.findById(roomId)
                .orElseThrow(() -> new NotFoundException("No room found with id: " + roomId));

        if (!roomMembershipRepository.existsByRoom_IdAndUser_Id(roomId, senderId)) {
            throw new ForbiddenException("You are not a member of room " + roomId);
        }

        User sender = userRepository.findById(senderId)
                .orElseThrow(() -> new NotFoundException("No user found with id: " + senderId));

        Message message = new Message(room, sender, content);
        message = messageRepository.save(message);

        return messageMapper.toResponse(message);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<MessageResponse> getMessageHistory(Long callerId, Long roomId, Pageable pageable) {
        if (!chatRoomRepository.existsById(roomId)) {
            throw new NotFoundException("No room found with id: " + roomId);
        }
        if (!roomMembershipRepository.existsByRoom_IdAndUser_Id(roomId, callerId)) {
            throw new ForbiddenException("You are not a member of room " + roomId);
        }

        return messageRepository.findByRoom_Id(roomId, pageable).map(messageMapper::toResponse);
    }
}
