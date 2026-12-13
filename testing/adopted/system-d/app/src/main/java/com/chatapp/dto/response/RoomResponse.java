package com.chatapp.dto.response;

import com.chatapp.entity.ChatRoomType;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "A chat room (DIRECT or GROUP), including its current members")
public record RoomResponse(

        @Schema(example = "10") Long id,

        @Schema(description = "Room display name -- always null for DIRECT rooms, required for GROUP rooms",
                example = "Engineering Team")
        String name,

        ChatRoomType type,

        @Schema(example = "2026-07-21T10:15:30") LocalDateTime createdAt,

        @Schema(description = "Current members of this room") List<UserSummaryResponse> participants
) {
}
