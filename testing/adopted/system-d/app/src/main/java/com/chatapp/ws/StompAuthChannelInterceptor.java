package com.chatapp.ws;

import com.chatapp.lab.LabDenylist;
import com.chatapp.repository.RoomMembershipRepository;
import com.chatapp.security.JwtService;
import com.chatapp.security.UserPrincipal;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.stereotype.Component;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Authenticates and authorizes every inbound STOMP frame before it reaches the broker
 * or an {@code @MessageMapping} handler:
 *
 * <ul>
 *     <li>{@code CONNECT} -- requires a valid {@code Authorization: Bearer <jwt>} STOMP
 *     header (STOMP frames carry arbitrary headers, unlike the raw WebSocket handshake,
 *     so this -- not a query param -- is the correct place to authenticate). The
 *     resolved {@link UserPrincipal} is attached to the session via
 *     {@code accessor.setUser(...)}; Spring then makes it available on every subsequent
 *     frame of the same session (SEND, SUBSCRIBE, ...), which is what lets
 *     {@code ChatWebSocketController} and {@code PresenceEventListener} know who sent
 *     a given frame or connected/disconnected.</li>
 *     <li>{@code SEND} to {@code /app/rooms/{roomId}/send} and {@code SUBSCRIBE} to
 *     {@code /topic/rooms/{roomId}} -- both require the authenticated user to be a
 *     member of {@code roomId}, checked directly against
 *     {@link RoomMembershipRepository} (kept intentionally lightweight/repository-only
 *     here rather than going through {@code RoomService}, since this runs on every
 *     frame). A non-member is rejected with a {@link StompAuthenticationException},
 *     which becomes a STOMP ERROR frame -- never a silent no-op and never an unhandled
 *     exception that crashes the session.</li>
 * </ul>
 */
@Component
public class StompAuthChannelInterceptor implements ChannelInterceptor {

    private static final Logger log = LoggerFactory.getLogger(StompAuthChannelInterceptor.class);

    private static final String AUTH_HEADER = "Authorization";
    private static final String BEARER_PREFIX = "Bearer ";

    private static final Pattern ROOM_SEND_DESTINATION = Pattern.compile("^/app/rooms/(\\d+)/send$");
    private static final Pattern ROOM_TOPIC_DESTINATION = Pattern.compile("^/topic/rooms/(\\d+)$");

    private final JwtService jwtService;
    private final RoomMembershipRepository roomMembershipRepository;
    // LAB PATCH (System D replication): access-token denylist + mode. Null-safe for unit tests using the 2-arg ctor.
    private final LabDenylist labDenylist;
    private final String wsMode;

    public StompAuthChannelInterceptor(JwtService jwtService, RoomMembershipRepository roomMembershipRepository) {
        this(jwtService, roomMembershipRepository, null, "baseline");
    }

    @Autowired
    public StompAuthChannelInterceptor(JwtService jwtService, RoomMembershipRepository roomMembershipRepository,
                                       LabDenylist labDenylist,
                                       @Value("${app.ws.mode:baseline}") String wsMode) {
        this.jwtService = jwtService;
        this.roomMembershipRepository = roomMembershipRepository;
        this.labDenylist = labDenylist;
        this.wsMode = wsMode;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null || accessor.getCommand() == null) {
            return message;
        }

        switch (accessor.getCommand()) {
            case CONNECT -> handleConnect(accessor);
            case SEND -> handleRoomScopedFrame(accessor, ROOM_SEND_DESTINATION);
            case SUBSCRIBE -> handleRoomScopedFrame(accessor, ROOM_TOPIC_DESTINATION);
            default -> {
                // UNSUBSCRIBE, ACK, DISCONNECT, etc. -- nothing to authorize here.
            }
        }
        return message;
    }

    private void handleConnect(StompHeaderAccessor accessor) {
        String header = accessor.getFirstNativeHeader(AUTH_HEADER);
        if (header == null || !header.startsWith(BEARER_PREFIX)) {
            log.warn("Rejected STOMP CONNECT: missing or malformed Authorization header");
            throw new StompAuthenticationException("Missing or malformed Authorization header on CONNECT");
        }

        UserPrincipal principal = jwtService.parseAndValidate(header.substring(BEARER_PREFIX.length()));
        if (principal == null) {
            log.warn("Rejected STOMP CONNECT: invalid or expired token");
            throw new StompAuthenticationException("Invalid or expired token");
        }

        // LAB PATCH: revoked access tokens cannot CONNECT (all modes).
        if (labDenylist != null && labDenylist.isRevoked(principal.jti())) {
            throw new StompAuthenticationException("token_revoked");
        }
        accessor.setUser(principal);
    }

    private void handleRoomScopedFrame(StompHeaderAccessor accessor, Pattern destinationPattern) {
        Long roomId = extractRoomId(destinationPattern, accessor.getDestination());
        if (roomId == null) {
            // Not a room-scoped destination (e.g. /topic/presence) -- nothing to check.
            return;
        }

        if (!(accessor.getUser() instanceof UserPrincipal principal)) {
            throw new StompAuthenticationException("Not authenticated");
        }

        // LAB PATCH: mitigated modes re-check the access-token denylist on every room frame.
        if (labDenylist != null && !"baseline".equals(wsMode) && labDenylist.isRevoked(principal.jti())) {
            throw new StompAuthenticationException("token_revoked");
        }

        if (!roomMembershipRepository.existsByRoom_IdAndUser_Id(roomId, principal.id())) {
            log.warn("Rejected STOMP {} to room {}: user {} is not a member", accessor.getCommand(), roomId, principal.id());
            throw new StompAuthenticationException("You are not a member of room " + roomId);
        }
    }

    private Long extractRoomId(Pattern pattern, String destination) {
        if (destination == null) {
            return null;
        }
        Matcher matcher = pattern.matcher(destination);
        return matcher.matches() ? Long.valueOf(matcher.group(1)) : null;
    }
}
