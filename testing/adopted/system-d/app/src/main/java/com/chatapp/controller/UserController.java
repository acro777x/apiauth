package com.chatapp.controller;

import com.chatapp.dto.response.ErrorResponse;
import com.chatapp.dto.response.UserSummaryResponse;
import com.chatapp.service.PresenceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Presence snapshot. Live presence changes are pushed to WebSocket subscribers of
 * {@code /topic/presence} (see {@code com.chatapp.ws.PresenceEventListener}) -- this
 * endpoint is only for the initial snapshot a client needs when it first loads.
 */
@RestController
@RequestMapping("/api/users")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Presence", description = "Snapshot of who is currently online. Live updates are pushed over " +
        "WebSocket to /topic/presence.")
public class UserController {

    private final PresenceService presenceService;

    public UserController(PresenceService presenceService) {
        this.presenceService = presenceService;
    }

    @GetMapping("/online")
    @Operation(
            summary = "List currently online users",
            description = "A user is ONLINE from the moment their WebSocket session connects until it disconnects " +
                    "(see com.chatapp.ws.PresenceEventListener). This is a point-in-time snapshot, not paginated."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Currently online users",
                    content = @Content(array = @ArraySchema(schema = @Schema(implementation = UserSummaryResponse.class)))),
            @ApiResponse(responseCode = "401", description = "Missing/invalid access token",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<List<UserSummaryResponse>> listOnlineUsers() {
        return ResponseEntity.ok(presenceService.listOnlineUsers());
    }
}
