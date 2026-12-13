package com.chatapp.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * The JSON payload of a WebSocket/STOMP {@code SEND} frame to {@code /app/rooms/{roomId}/send}.
 * Not a REST request body, so it isn't Swagger-documented -- see the README's "WebSocket
 * protocol" section instead.
 */
public class SendMessageRequest {

    @NotBlank(message = "content is required")
    @Size(max = 2000, message = "content must be at most 2000 characters")
    private String content;

    public SendMessageRequest() {
    }

    public SendMessageRequest(String content) {
        this.content = content;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }
}
