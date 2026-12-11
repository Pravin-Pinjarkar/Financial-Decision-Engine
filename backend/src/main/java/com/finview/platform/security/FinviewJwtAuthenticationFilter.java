package com.finview.platform.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class FinviewJwtAuthenticationFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(FinviewJwtAuthenticationFilter.class);
    private static final long INACTIVITY_TIMEOUT_MS = 15 * 60 * 1000L;

    private final FinviewJwtService jwtService;
    private final ConcurrentHashMap<String, Long> lastActivityByToken = new ConcurrentHashMap<>();

    public FinviewJwtAuthenticationFilter(FinviewJwtService jwtService) {
        this.jwtService = jwtService;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        if (path == null) return false;
        boolean skip = path.equals("/api/auth/login")
                || path.equals("/api/auth/register")
                || path.equals("/api/auth/banks")
                || path.equals("/api/auth/forgot-password")
                || path.equals("/api/auth/verify-reset-otp")
                || path.equals("/api/auth/reset-password")
                || path.startsWith("/api/auth/password-reset/")
                || path.startsWith("/api/oauth2/gmail/")
                || path.startsWith("/api/auth/otp/")
                || path.startsWith("/api/auth/face/");
        if (skip && (path.equals("/api/auth/forgot-password")
                || path.equals("/api/auth/verify-reset-otp")
                || path.equals("/api/auth/reset-password")
                || path.startsWith("/api/auth/password-reset/"))) {
            String corrId = request.getHeader("X-Correlation-ID");
            if (corrId == null || corrId.isBlank()) {
                corrId = java.util.UUID.randomUUID().toString().substring(0, 8);
            }
            request.setAttribute("finview.correlationId", corrId);
            org.slf4j.MDC.put("correlationId", corrId);
            log.info("[AuthFlow] FORGOT_PASSWORD_RECEIVED correlationId={} method={} path={}", corrId, request.getMethod(), path);
            log.info("[AuthFlow] SECURITY_FILTER_PASSED correlationId={} publicEndpoint=true", corrId);
        }
        return skip;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {

        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            String token = header.substring(7).trim();
            if (!token.isEmpty()) {
                long now = System.currentTimeMillis();
                Long lastActivity = lastActivityByToken.get(token);
                if (lastActivity != null && (now - lastActivity) > INACTIVITY_TIMEOUT_MS) {
                    lastActivityByToken.remove(token);
                    SecurityContextHolder.clearContext();
                    response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                    response.setContentType("application/json");
                    response.getWriter().write("{\"error\":\"SESSION_EXPIRED\",\"message\":\"Session expired due to 15 minutes of inactivity\"}");
                    return;
                }
                try {
                    FinviewPrincipal principal = jwtService.parseToken(token);
                    boolean isBackground = "true".equalsIgnoreCase(request.getHeader("X-Finview-Background"))
                            || request.getRequestURI().endsWith("/health");
                    if (!isBackground || lastActivity == null) {
                        lastActivityByToken.put(token, now);
                    }
                    java.util.ArrayList<SimpleGrantedAuthority> authorities = new java.util.ArrayList<>();
                    authorities.add(new SimpleGrantedAuthority("ROLE_" + principal.getRole().name()));
                    if (principal.getRole() == com.finview.platform.model.FinviewRole.FINANCIAL_ANALYST
                            || principal.getRole() == com.finview.platform.model.FinviewRole.MANAGER
                            || principal.getRole() == com.finview.platform.model.FinviewRole.AUDITOR) {
                        authorities.add(new SimpleGrantedAuthority("ROLE_CREDIT_MANAGER"));
                    }
                    UsernamePasswordAuthenticationToken auth =
                            new UsernamePasswordAuthenticationToken(principal, token, authorities);
                    auth.setDetails(new org.springframework.security.web.authentication.WebAuthenticationDetailsSource().buildDetails(request));
                    var context = SecurityContextHolder.createEmptyContext();
                    context.setAuthentication(auth);
                    SecurityContextHolder.setContext(context);
                } catch (Exception ex) {
                    log.warn("FinView JWT authentication failed on {} {}: {}", request.getMethod(), request.getRequestURI(), ex.getMessage());
                    SecurityContextHolder.clearContext();
                }
            }
        }
        filterChain.doFilter(request, response);
    }
}
