package com.lab.apiauth.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public Denylist denylist() {
        return new InMemoryDenylist();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
                                                   DenylistFilter denylistFilter,
                                                   org.springframework.beans.factory.ObjectProvider<DpopProofFilter> dpopFilter)
            throws Exception {
        http
            .csrf(csrf -> csrf.disable()) // stateless bearer API; WS handshake is authenticated, not cookie-session based in Design A/B
            .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/actuator/health", "/error").permitAll()
                .requestMatchers("/api/**", "/auth/**", "/ws", "/ws/**").authenticated()
                .anyRequest().denyAll())
            // Accept BOTH "Bearer <t>" (C1) and "DPoP <t>" (C2) schemes: Spring's default
            // resolver only handles Bearer, which would 401 every DPoP request before our filter.
            .oauth2ResourceServer(oauth -> oauth
                .bearerTokenResolver(request -> {
                    String h = request.getHeader("Authorization");
                    if (h == null) return null;
                    if (h.startsWith("Bearer ")) return h.substring("Bearer ".length()).trim();
                    if (h.startsWith("DPoP ")) return h.substring("DPoP ".length()).trim();
                    return null;
                })
                .jwt(jwt -> {}))
            .addFilterAfter(denylistFilter, BearerTokenAuthenticationFilter.class);

        dpopFilter.ifAvailable(filter ->
            http.addFilterAfter(filter, BearerTokenAuthenticationFilter.class));
        return http.build();
    }
}
