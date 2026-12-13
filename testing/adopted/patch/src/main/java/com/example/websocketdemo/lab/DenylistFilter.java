package com.example.websocketdemo.lab;

import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;

/** Rejects denylisted tokens on NEW HTTP requests (incl. the STOMP upgrade). Does not stop open STOMP sessions by itself. */
@Component
public class DenylistFilter extends OncePerRequestFilter {
    private final LabDenylist denylist;

    public DenylistFilter(LabDenylist denylist) { this.denylist = denylist; }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        if (a instanceof JwtAuthenticationToken) {
            Jwt jwt = ((JwtAuthenticationToken) a).getToken();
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
