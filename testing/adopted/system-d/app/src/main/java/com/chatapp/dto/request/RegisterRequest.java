package com.chatapp.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "New account registration. username is what's shown in chat and must be unique, separate " +
        "from the login email.")
public class RegisterRequest {

    @Schema(description = "Unique email address, used as the login username", example = "jane.doe@example.com")
    @NotBlank(message = "email is required")
    @Email(message = "email must be a well-formed email address")
    private String email;

    @Schema(description = "Plaintext password (hashed with BCrypt before storage, never persisted as-is)", example = "SecurePass123!")
    @NotBlank(message = "password is required")
    @Size(min = 8, message = "password must be at least 8 characters")
    private String password;

    @Schema(description = "Unique display name shown in chat", example = "janedoe")
    @NotBlank(message = "username is required")
    @Size(min = 3, max = 50, message = "username must be between 3 and 50 characters")
    private String username;

    public RegisterRequest() {
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }
}
