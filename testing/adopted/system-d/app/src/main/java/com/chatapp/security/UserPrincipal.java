package com.chatapp.security;

import java.security.Principal;

/**
 * The authenticated caller, extracted from a validated JWT access token. Used both as
 * the Spring Security {@code Authentication} principal on the REST path (set by
 * {@link JwtAuthenticationFilter}, retrieved via {@code @AuthenticationPrincipal
 * UserPrincipal}) and as the STOMP session {@link Principal} on the WebSocket path (set
 * by {@code com.chatapp.ws.StompAuthChannelInterceptor} on {@code CONNECT}, retrieved
 * via a plain {@code Principal} argument on {@code @MessageMapping} methods) -- same
 * class, same JWT-derived identity, two different transports.
 */
public record UserPrincipal(Long id, String email, String username, String jti) implements Principal {

    @Override
    public String getName() {
        return String.valueOf(id);
    }
}
