package com.chatapp.controller;

import com.chatapp.dto.request.AddParticipantRequest;
import com.chatapp.dto.request.CreateGroupRoomRequest;
import com.chatapp.dto.response.ErrorResponse;
import com.chatapp.dto.response.MessageResponse;
import com.chatapp.dto.response.RoomResponse;
import com.chatapp.security.UserPrincipal;
import com.chatapp.service.MessageService;
import com.chatapp.service.RoomService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Room management and message history -- the REST "management + history" surface. The
 * actual realtime send/receive path is WebSocket/STOMP (see the README), not exposed
 * here.
 */
@RestController
@RequestMapping("/api/rooms")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Rooms", description = "Create/browse chat rooms (DIRECT or GROUP) and read persisted message history. " +
        "All endpoints require authentication.")
public class RoomController {

    private final RoomService roomService;
    private final MessageService messageService;

    public RoomController(RoomService roomService, MessageService messageService) {
        this.roomService = roomService;
        this.messageService = messageService;
    }

    @PostMapping
    @Operation(
            summary = "Create a GROUP room",
            description = "The caller is automatically included as a member in addition to the listed " +
                    "participantUserIds. All participant ids must reference existing users, or the request fails " +
                    "with 400."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Room created",
                    content = @Content(schema = @Schema(implementation = RoomResponse.class))),
            @ApiResponse(responseCode = "400", description = "Validation failed, or a participantUserIds entry " +
                    "doesn't reference an existing user",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Missing/invalid access token",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<RoomResponse> createGroupRoom(@AuthenticationPrincipal UserPrincipal principal,
                                                          @Valid @RequestBody CreateGroupRoomRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(roomService.createGroupRoom(principal.id(), request));
    }

    @PostMapping("/direct/{userId}")
    @Operation(
            summary = "Get or create a DIRECT room with another user",
            description = "Idempotent: if a DIRECT room already exists between exactly the caller and userId, it " +
                    "is returned as-is rather than creating a duplicate. DIRECT rooms are fixed at these two " +
                    "participants and can never have members added."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Existing or newly created DIRECT room",
                    content = @Content(schema = @Schema(implementation = RoomResponse.class))),
            @ApiResponse(responseCode = "400", description = "userId equals the caller's own id",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Missing/invalid access token",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "No user found with the given userId",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<RoomResponse> getOrCreateDirectRoom(@AuthenticationPrincipal UserPrincipal principal,
                                                                @Parameter(description = "The other participant's user id")
                                                                @PathVariable Long userId) {
        return ResponseEntity.ok(roomService.getOrCreateDirectRoom(principal.id(), userId));
    }

    @GetMapping
    @Operation(
            summary = "List rooms the caller is a member of",
            description = "Paginated, includes participant usernames for each room."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Page of rooms"),
            @ApiResponse(responseCode = "401", description = "Missing/invalid access token",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<Page<RoomResponse>> listRooms(@AuthenticationPrincipal UserPrincipal principal,
                                                          @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(roomService.listRoomsForUser(principal.id(), pageable));
    }

    @GetMapping("/{id}")
    @Operation(
            summary = "Get room detail",
            description = "Includes the room's current members. Returns 403 (not 404) if the room exists but the " +
                    "caller isn't a member, so callers can distinguish 'not yours' from 'doesn't exist'."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Room detail",
                    content = @Content(schema = @Schema(implementation = RoomResponse.class))),
            @ApiResponse(responseCode = "401", description = "Missing/invalid access token",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "Caller is not a member of this room",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "No room found with the given id",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<RoomResponse> getRoomDetail(@AuthenticationPrincipal UserPrincipal principal,
                                                        @PathVariable Long id) {
        return ResponseEntity.ok(roomService.getRoomDetail(principal.id(), id));
    }

    @PostMapping("/{id}/participants")
    @Operation(
            summary = "Add a participant to a GROUP room",
            description = "Only existing members may add others. Fails with 400 if the room is DIRECT (fixed at 2 " +
                    "participants, not extensible), 403 if the caller isn't a member, 404 if userId doesn't " +
                    "reference an existing user, and 409 if userId is already a member."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Updated room detail",
                    content = @Content(schema = @Schema(implementation = RoomResponse.class))),
            @ApiResponse(responseCode = "400", description = "Validation failed, or the room is DIRECT",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Missing/invalid access token",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "Caller is not a member of this room",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Room or userId not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "userId is already a member of this room",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<RoomResponse> addParticipant(@AuthenticationPrincipal UserPrincipal principal,
                                                         @PathVariable Long id,
                                                         @Valid @RequestBody AddParticipantRequest request) {
        return ResponseEntity.ok(roomService.addParticipant(principal.id(), id, request.getUserId()));
    }

    @GetMapping("/{id}/messages")
    @Operation(
            summary = "Get paginated message history for a room",
            description = "Defaults to newest-first (sentAt descending). Pass e.g. ?sort=sentAt,asc to reverse. " +
                    "Returns 403 if the caller isn't a member of the room."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Page of messages",
                    content = @Content(schema = @Schema(implementation = MessageResponse.class))),
            @ApiResponse(responseCode = "401", description = "Missing/invalid access token",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "Caller is not a member of this room",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "No room found with the given id",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<Page<MessageResponse>> getMessageHistory(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long id,
            @PageableDefault(size = 20, sort = "sentAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ResponseEntity.ok(messageService.getMessageHistory(principal.id(), id, pageable));
    }
}
