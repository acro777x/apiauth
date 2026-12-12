package com.lab.apiauth.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Rejects denylisted (revoked) access tokens on NEW HTTP requests (E4/TC-08).
 * Does NOT by itself stop an already-open WebSocket — that is mode-dependent (DECISIONS ⑨).
 */
@Component
public class DenylistFilter extends OncePerRequestFilter {
    private final Denylist denylist;

    public DenylistFilter(Denylist denylist) {
        this.denylist = denylist;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws jakarta.servlet.ServletException, java.io.IOException {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        if (a instanceof JwtAuthenticationToken jat) {
            Jwt jwt = jat.getToken();
            if (denylist.isRevoked(jwt.getIssuer().toString(), jwt.getId())) {
                res.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                res.setContentType(MediaType.APPLICATION_JSON_VALUE);
                res.getWriter().write("{\"error\":\"token_revoked\"}");
                return;
            }
        }
        chain.doFilter(req, res);
    }
}
