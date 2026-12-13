package com.chatapp.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * General API metadata plus a "bearerAuth" HTTP-bearer security scheme, referenced by
 * {@code @SecurityRequirement(name = "bearerAuth")} on every controller/operation that
 * requires a JWT. Covers the REST surface only -- the WebSocket/STOMP protocol (which
 * springdoc can't document, since it isn't a normal REST resource) is documented in the
 * README instead.
 */
@Configuration
@SecurityScheme(
        name = "bearerAuth",
        type = SecuritySchemeType.HTTP,
        scheme = "bearer",
        bearerFormat = "JWT",
        description = "Paste the accessToken returned by POST /api/auth/login or POST /api/auth/refresh (without the 'Bearer ' prefix -- Swagger UI adds it). The same token is also the credential for the WebSocket/STOMP CONNECT frame -- see the README."
)
@OpenAPIDefinition
public class OpenApiConfig {

    @Bean
    public OpenAPI chatAppOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Real-time Chat App API")
                        .description("REST management/history surface for a WebSocket/STOMP chat application: "
                                + "JWT-authenticated accounts (register/login/refresh/logout with revocable refresh "
                                + "tokens), DIRECT (1:1, idempotently get-or-created) and GROUP chat rooms, "
                                + "membership management, paginated persisted message history, and an online-users "
                                + "snapshot. The actual realtime messaging path (connect, subscribe, send, live "
                                + "broadcast) runs over STOMP-over-WebSocket at /ws and is documented in the "
                                + "project README rather than here, since it isn't a REST resource springdoc can "
                                + "describe. Built as a portfolio project demonstrating Spring's WebSocket message "
                                + "broker, per-frame JWT authentication via a custom ChannelInterceptor, and "
                                + "room-membership authorization enforced on both SEND and SUBSCRIBE.")
                        .version("v1.0")
                        .contact(new Contact().name("Arpit Kumar").email("arpit23111999@gmail.com"))
                        .license(new License().name("MIT")));
    }
}
