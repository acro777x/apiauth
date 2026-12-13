package com.chatapp.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

@Schema(description = "A user account, never including the password hash")
public record UserResponse(

        @Schema(example = "1") Long id,
        @Schema(example = "jane.doe@example.com") String email,
        @Schema(example = "janedoe") String username,
        @Schema(example = "2026-07-21T10:15:30") LocalDateTime createdAt
) {
}
