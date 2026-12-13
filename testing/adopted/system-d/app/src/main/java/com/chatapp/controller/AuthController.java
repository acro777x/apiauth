package com.chatapp.controller;

import com.chatapp.dto.request.LoginRequest;
import com.chatapp.dto.request.RefreshRequest;
import com.chatapp.dto.request.RegisterRequest;
import com.chatapp.dto.response.AuthResponse;
import com.chatapp.dto.response.ErrorResponse;
import com.chatapp.dto.response.UserResponse;
import com.chatapp.security.UserPrincipal;
import com.chatapp.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Account registration and JWT session lifecycle: register, login, refresh, logout.
 * The same access token returned here is also the credential presented on the STOMP
 * {@code CONNECT} frame's {@code Authorization} header for the WebSocket path -- see
 * the README's "WebSocket protocol" section.
 */
@RestController
@RequestMapping("/api/auth")
@Tag(name = "Auth", description = "Registration and JWT session lifecycle (login/refresh/logout). The issued access " +
        "token is used both as a REST bearer token and as the STOMP CONNECT Authorization header.")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    @Operation(
            summary = "Register a new account",
            description = "Public. Both email and username must be unique -- username is what's shown to other " +
                    "users in chat. Returns 409 if either is already taken."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Account created",
                    content = @Content(schema = @Schema(implementation = UserResponse.class))),
            @ApiResponse(responseCode = "400", description = "Request body failed validation",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "Email or username already taken",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<UserResponse> register(@Valid @RequestBody RegisterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.register(request));
    }

    @PostMapping("/login")
    @Operation(
            summary = "Log in",
            description = "Public. Returns a short-lived access token (use as 'Authorization: Bearer <accessToken>' " +
                    "on protected REST requests, and as the STOMP CONNECT frame's Authorization header for the " +
                    "WebSocket path) and a long-lived refresh token, persisted server-side so it can be revoked via " +
                    "/api/auth/logout."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Login succeeded",
                    content = @Content(schema = @Schema(implementation = AuthResponse.class))),
            @ApiResponse(responseCode = "400", description = "Request body failed validation",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Invalid email or password",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(authService.login(request));
    }

    @PostMapping("/refresh")
    @Operation(
            summary = "Exchange a refresh token for a new access token",
            description = "Public (the refresh token itself is the credential). The presented refresh token is " +
                    "single-use: it is revoked as part of this call and a brand new refresh token is returned " +
                    "alongside the new access token."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "New token pair issued",
                    content = @Content(schema = @Schema(implementation = AuthResponse.class))),
            @ApiResponse(responseCode = "400", description = "Request body failed validation",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Refresh token is invalid, expired, or already revoked",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<AuthResponse> refresh(@Valid @RequestBody RefreshRequest request) {
        return ResponseEntity.ok(authService.refresh(request));
    }

    @PostMapping("/logout")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(
            summary = "Log out (revoke a refresh token)",
            description = "Requires a valid access token. Revokes the refresh token supplied in the request body, " +
                    "provided it belongs to the caller -- this ends that specific session; other active " +
                    "sessions/devices for the same account are unaffected."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Refresh token revoked"),
            @ApiResponse(responseCode = "400", description = "Request body failed validation",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Missing/invalid access token, or the refresh token " +
                    "is invalid/expired/already revoked/doesn't belong to the caller",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<Void> logout(@AuthenticationPrincipal UserPrincipal principal,
                                        @Valid @RequestBody RefreshRequest request) {
        authService.logout(principal.id(), request);
        return ResponseEntity.noContent().build();
    }
}
