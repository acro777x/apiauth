package com.example.websocketdemo.lab;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configuration.WebSecurityConfigurerAdapter;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtDecoders;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationFilter;

/**
 * Spring Boot 2.5 / Security 5.5 era config for the ADOPTED app.
 * JWT issuer/JWK URI come from app.jwt.* (set from JWT_ISSUER/JWT_JWK_SET_URI env in application.properties).
 * Accepts BOTH "Bearer <t>" and "DPoP <t>" Authorization schemes (custom resolver).
 */
@Configuration
@EnableWebSecurity
public class LabSecurityConfig extends WebSecurityConfigurerAdapter {

    private final DenylistFilter denylistFilter;
    private final ObjectProvider<DpopUpgradeFilter> dpopFilter;
    private final String issuerUri;

    public LabSecurityConfig(DenylistFilter denylistFilter, ObjectProvider<DpopUpgradeFilter> dpopFilter,
                             @Value("${app.jwt.issuer-uri:}") String issuerUri) {
        this.denylistFilter = denylistFilter;
        this.dpopFilter = dpopFilter;
        this.issuerUri = issuerUri;
    }

    @Bean
    public JwtDecoder labJwtDecoder() {
        if (issuerUri == null || issuerUri.isBlank()) {
            throw new IllegalStateException("JWT_ISSUER / app.jwt.issuer-uri must be set (see adopted/README)");
        }
        return JwtDecoders.fromIssuerLocation(issuerUri);
    }

    @Override
    protected void configure(HttpSecurity http) throws Exception {
        http
            .csrf().disable()
            .sessionManagement().sessionCreationPolicy(SessionCreationPolicy.STATELESS).and()
            .authorizeRequests(auth -> auth
                .antMatchers("/actuator/health", "/error").permitAll()
                .antMatchers("/api/**", "/auth/**", "/ws/**", "/ws-raw/**", "/ws-raw").authenticated()
                .anyRequest().permitAll())
            .oauth2ResourceServer(oauth -> oauth
                .bearerTokenResolver(request -> {
                    String h = request.getHeader("Authorization");
                    if (h == null) return null;
                    if (h.startsWith("Bearer ")) return h.substring("Bearer ".length()).trim();
                    if (h.startsWith("DPoP ")) return h.substring("DPoP ".length()).trim();
                    return null;
                })
                .jwt(jwt -> jwt.decoder(labJwtDecoder())))
            .addFilterAfter(denylistFilter, BearerTokenAuthenticationFilter.class);
        dpopFilter.ifAvailable(f -> http.addFilterAfter(f, BearerTokenAuthenticationFilter.class));
    }
}
