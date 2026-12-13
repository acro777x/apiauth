package com.chatapp.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.List;

@Schema(description = "Create a new GROUP room. The caller is automatically included as a member in addition to " +
        "the listed participants.")
public class CreateGroupRoomRequest {

    @Schema(description = "Room display name", example = "Engineering Team")
    @NotBlank(message = "name is required")
    private String name;

    @Schema(description = "User ids to add as members alongside the caller. All ids must reference existing users.",
            example = "[2, 3]")
    @NotNull(message = "participantUserIds is required")
    private List<Long> participantUserIds;

    public CreateGroupRoomRequest() {
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public List<Long> getParticipantUserIds() {
        return participantUserIds;
    }

    public void setParticipantUserIds(List<Long> participantUserIds) {
        this.participantUserIds = participantUserIds;
    }
}
