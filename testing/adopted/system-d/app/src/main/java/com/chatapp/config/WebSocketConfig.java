package com.chatapp.config;

import com.chatapp.ws.StompAuthChannelInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

/**
 * Wires the STOMP-over-WebSocket endpoint at {@code /ws} (SockJS-wrapped for broad
 * client compatibility) with a plain in-memory broker on {@code /topic} and an
 * application prefix of {@code /app} for messages routed to {@code @MessageMapping}
 * handlers (see {@code com.chatapp.ws.ChatWebSocketController}).
 *
 * <p>{@link StompAuthChannelInterceptor} is registered on the <em>inbound</em> channel
 * only -- it authenticates CONNECT frames and authorizes SEND/SUBSCRIBE frames against
 * room membership before they're dispatched to the broker or to an
 * {@code @MessageMapping} method. Nothing needs to run on the outbound channel: the
 * server never sends to a destination a client hasn't already been allowed to
 * subscribe to.
 *
 * <p>A single in-memory broker is sufficient at this scope for a single app instance.
 * A multi-instance deployment would need to swap {@code enableSimpleBroker} for
 * {@code enableStompBrokerRelay} pointed at an external STOMP broker (e.g. RabbitMQ) so
 * all instances share subscriptions -- out of scope here, noted in the README.
 */
@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    private final StompAuthChannelInterceptor stompAuthChannelInterceptor;

    public WebSocketConfig(StompAuthChannelInterceptor stompAuthChannelInterceptor) {
        this.stompAuthChannelInterceptor = stompAuthChannelInterceptor;
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint("/ws").setAllowedOriginPatterns("*").withSockJS();
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        registry.enableSimpleBroker("/topic");
        registry.setApplicationDestinationPrefixes("/app");
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(stompAuthChannelInterceptor);
    }
}
