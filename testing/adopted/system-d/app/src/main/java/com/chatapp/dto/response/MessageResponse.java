package com.chatapp.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

@Schema(description = "A persisted chat message. This exact shape is both returned by the REST history endpoint " +
        "and broadcast live to /topic/rooms/{roomId} after a successful WebSocket SEND.")
public record MessageResponse(

        @Schema(example = "501") Long id,
        @Schema(example = "10") Long roomId,
        @Schema(example = "3") Long senderId,
        @Schema(example = "janedoe") String senderUsername,
        @Schema(example = "Hey, how's it going?") String content,
        @Schema(example = "2026-07-21T10:16:02") LocalDateTime sentAt
) {
}
