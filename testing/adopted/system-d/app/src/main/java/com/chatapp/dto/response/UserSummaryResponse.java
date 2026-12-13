package com.chatapp.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Minimal user reference (id + display username), used wherever a full user record isn't needed")
public record UserSummaryResponse(

        @Schema(example = "1") Long id,
        @Schema(example = "janedoe") String username
) {
}
