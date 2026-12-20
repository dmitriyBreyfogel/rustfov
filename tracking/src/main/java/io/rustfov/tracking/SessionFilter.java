package io.rustfov.tracking;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
class SessionFilter extends OncePerRequestFilter {
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        response.setHeader("Cache-Control", "no-store");
        response.setHeader("Referrer-Policy", "no-referrer");
        if (!"GET".equals(request.getMethod())) {
            var session = request.getSession(false);
            String token = request.getHeader("X-CSRF-Token");
            if (session == null || token == null || !token.equals(session.getAttribute("csrf"))) {
                response.sendError(403);
                return;
            }
        }
        chain.doFilter(request, response);
    }
}
