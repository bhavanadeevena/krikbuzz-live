
package com.krikbuzz.security;

import jakarta.servlet.*;
import jakarta.servlet.http.*;

import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
public class AuthFilter extends OncePerRequestFilter {

    private final JwtService jwt;

    public AuthFilter(JwtService jwt) {
        this.jwt = jwt;
    }
@Override
protected boolean shouldNotFilter(HttpServletRequest request) {
    String path = request.getServletPath();

    return request.getMethod().equalsIgnoreCase("OPTIONS")
            || path.equals("/api/health")
            || path.equals("/api/auth/signup")
            || path.equals("/api/auth/login")
            || path.startsWith("/ws");
}

    @Override
    protected void doFilterInternal(
            HttpServletRequest req,
            HttpServletResponse res,
            FilterChain chain)
            throws ServletException, IOException {

        String header = req.getHeader("Authorization");

        if (header != null && header.startsWith("Bearer ")) {
            try {
                var claims = jwt.parse(header.substring(7));

                req.setAttribute(
                        "uid",
                        ((Number) claims.get("uid")).longValue()
                );

                req.setAttribute("email", claims.getSubject());
                req.setAttribute("role", claims.get("role"));

            } catch (Exception e) {
                res.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                res.setContentType("application/json");
                res.getWriter().write(
                        "{\"message\":\"Invalid or expired login token. Please log in again.\"}"
                );
                return;
            }
        }

        chain.doFilter(req, res);
    }
}
