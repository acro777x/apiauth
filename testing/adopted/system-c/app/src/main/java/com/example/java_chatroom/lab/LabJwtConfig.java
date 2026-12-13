package com.example.java_chatroom.lab;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtDecoders;
import org.springframework.security.oauth2.jwt.JwtException;

/** Lab JWT decoder (same issuer as Systems A/B). If no issuer configured, decoding always fails
 *  (JWT/DPoP experiment paths unavailable; upstream HttpSession browser flow still works). */
@Configuration
public class LabJwtConfig {

    @Bean
    public JwtDecoder labJwtDecoder(@Value("${app.jwt.issuer-uri:}") String issuerUri) {
        if (issuerUri == null || issuerUri.isBlank()) {
            return token -> { throw new JwtException("JWT issuer not configured (set JWT_ISSUER)"); };
        }
        return JwtDecoders.fromIssuerLocation(issuerUri);
    }
}
