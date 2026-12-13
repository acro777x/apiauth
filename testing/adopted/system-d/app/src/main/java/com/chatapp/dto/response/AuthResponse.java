package com.chatapp.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "A freshly issued access/refresh token pair")
public record AuthResponse(

        @Schema(description = "Short-lived JWT access token; send as 'Authorization: Bearer <accessToken>'")
        String accessToken,

        @Schema(description = "Long-lived, single-use, database-backed opaque refresh token")
        String refreshToken,

        @Schema(example = "Bearer") String tokenType,

        @Schema(description = "Access token lifetime in seconds", example = "900") long expiresIn
) {
}
