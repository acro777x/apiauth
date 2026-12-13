package com.chatapp.ws;

import org.springframework.messaging.MessagingException;

/**
 * Thrown by {@link StompAuthChannelInterceptor} to reject a CONNECT/SEND/SUBSCRIBE
 * frame. Throwing from {@code ChannelInterceptor#preSend} is the standard Spring
 * idiom for rejecting an inbound STOMP frame: the exception propagates out of
 * {@code clientInboundChannel.send(...)}, which {@code StompSubProtocolHandler}
 * catches and converts into a STOMP ERROR frame sent back to the client (and, for a
 * failed CONNECT, the session is not allowed to proceed) -- so no unhandled exception
 * ever reaches the client and no session is silently left in a bad state.
 */
public class StompAuthenticationException extends MessagingException {

    public StompAuthenticationException(String message) {
        super(message);
    }
}
