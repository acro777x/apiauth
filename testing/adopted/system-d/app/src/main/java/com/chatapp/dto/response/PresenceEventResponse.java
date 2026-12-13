package com.chatapp.dto.response;

import com.chatapp.entity.PresenceStatus;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Broadcast to /topic/presence whenever a user connects or disconnects over WebSocket. " +
        "Not part of the REST surface -- documented here only because it shares the response DTO package.")
public record PresenceEventResponse(

        @Schema(example = "3") Long userId,
        @Schema(example = "janedoe") String username,
        PresenceStatus status
) {
}
