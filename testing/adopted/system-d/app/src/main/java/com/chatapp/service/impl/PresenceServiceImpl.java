package com.chatapp.service.impl;

import com.chatapp.dto.response.UserSummaryResponse;
import com.chatapp.entity.PresenceStatus;
import com.chatapp.entity.User;
import com.chatapp.entity.UserPresence;
import com.chatapp.exception.NotFoundException;
import com.chatapp.repository.UserPresenceRepository;
import com.chatapp.repository.UserRepository;
import com.chatapp.service.PresenceService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Backs the {@code /api/users/online} snapshot and is driven exclusively by WebSocket
 * connect/disconnect events (see {@code com.chatapp.ws.PresenceEventListener}) -- there
 * is no REST write endpoint for presence.
 */
@Service
public class PresenceServiceImpl implements PresenceService {

    private static final Logger log = LoggerFactory.getLogger(PresenceServiceImpl.class);

    private final UserPresenceRepository userPresenceRepository;
    private final UserRepository userRepository;

    public PresenceServiceImpl(UserPresenceRepository userPresenceRepository, UserRepository userRepository) {
        this.userPresenceRepository = userPresenceRepository;
        this.userRepository = userRepository;
    }

    @Override
    @Transactional
    public void markOnline(Long userId) {
        updateStatus(userId, PresenceStatus.ONLINE);
    }

    @Override
    @Transactional
    public void markOffline(Long userId) {
        updateStatus(userId, PresenceStatus.OFFLINE);
    }

    /**
     * Presence is best-effort: two connect/disconnect events for the same user firing
     * in close succession (e.g. a flaky client reconnect, or -- as seen under test --
     * a disconnect event still in flight when a concurrent cleanup deletes the row)
     * can race on the same {@link UserPresence} row. Rather than let that surface as an
     * unhandled exception on a WebSocket session lifecycle thread, the last write loses
     * quietly -- presence is a point-in-time convenience, not data whose loss on a rare
     * race is worth crashing anything over.
     */
    private void updateStatus(Long userId, PresenceStatus status) {
        try {
            UserPresence presence = userPresenceRepository.findByUser_Id(userId).orElseGet(() -> newPresence(userId));
            presence.setStatus(status);
            presence.setLastSeenAt(LocalDateTime.now());
            userPresenceRepository.save(presence);
        } catch (OptimisticLockingFailureException e) {
            log.warn("Skipped presence update to {} for user {} due to a concurrent modification", status, userId);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<UserSummaryResponse> listOnlineUsers() {
        return userPresenceRepository.findAllByStatus(PresenceStatus.ONLINE).stream()
                .map(p -> new UserSummaryResponse(p.getUser().getId(), p.getUser().getUsername()))
                .toList();
    }

    private UserPresence newPresence(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("No user found with id: " + userId));
        return new UserPresence(user, PresenceStatus.OFFLINE);
    }
}
