package com.chatapp.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

@Schema(description = "Add an existing user as a member of a GROUP room")
public class AddParticipantRequest {

    @Schema(description = "Id of the user to add", example = "5")
    @NotNull(message = "userId is required")
    private Long userId;

    public AddParticipantRequest() {
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }
}
