package com.example.java_chatroom.lab;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;

/**
 * LAB PATCH: placeholder chain so Boot's auto-configured security (pulled in by the
 * oauth2-resource-server starter, needed only for JwtDecoder) does not lock out
 * upstream HttpSession browser flow. JWT/DPoP checks for experiment paths are
 * performed explicitly in lab interceptors/controllers.
 */
@Configuration
@EnableWebSecurity
public class LabSecurityConfig {
    @Bean
    public SecurityFilterChain labFilterChain(HttpSecurity http) throws Exception {
        http
            .csrf(csrf -> csrf.disable())
            .authorizeHttpRequests(auth -> auth.anyRequest().permitAll());
        return http.build();
    }
}
