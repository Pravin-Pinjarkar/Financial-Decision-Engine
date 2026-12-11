package com.finview.platform.security;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class FinviewSecurityConfig {

    private final FinviewJwtAuthenticationFilter jwtFilter;
    private final List<String> allowedOrigins;

    public FinviewSecurityConfig(
            FinviewJwtAuthenticationFilter jwtFilter,
            @Value("${finview.cors.allowed-origins:http://localhost:5173,http://localhost:3000,http://localhost:8080}") String origins) {
        this.jwtFilter = jwtFilter;
        this.allowedOrigins = Arrays.stream(origins.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public UserDetailsService userDetailsService() {
        // Suppresses Spring Boot's default in-memory user & generated password warning;
        // all authentication is handled via stateless JWT + FinviewAuthService.
        return username -> {
            throw new UsernameNotFoundException("Use FinView JWT authentication");
        };
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .csrf(csrf -> csrf.disable())
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .securityContext(sc -> sc.requireExplicitSave(false))
                .exceptionHandling(eh -> eh
                        .authenticationEntryPoint((req, res, ex) -> {
                            res.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                            res.setContentType("application/json");
                            res.getWriter().write("{\"error\":\"Unauthorized\",\"message\":\"Valid authentication token required\"}");
                        })
                        .accessDeniedHandler((req, res, ex) -> {
                            res.setStatus(HttpServletResponse.SC_FORBIDDEN);
                            res.setContentType("application/json");
                            res.getWriter().write("{\"error\":\"Forbidden\",\"message\":\""
                                    + (ex.getMessage() != null ? ex.getMessage().replace("\"", "'") : "Access denied for current role or bank")
                                    + "\"}");
                        })
                )
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers(HttpMethod.GET,
                                "/", "/index.html", "/assets/**", "/favicon.ico", "/robots.txt", "/*.svg", "/*.png", "/*.css", "/*.js",
                                "/login", "/register", "/forgot-password", "/dashboard", "/intelligence/**", "/decision/**", "/monitoring/**", "/system/**"
                        ).permitAll()
                        .requestMatchers(
                                "/error", "/ws/**", "/actuator/health",
                                "/api/health", "/api/finview/health", "/api/cross-border/health",
                                "/api/auth/login", "/api/auth/register", "/api/auth/banks",
                                "/api/auth/otp/**", "/api/auth/face/**",
                                "/api/auth/forgot-password", "/api/auth/verify-reset-otp", "/api/auth/reset-password",
                                "/api/auth/password-reset/**",
                                "/api/oauth2/gmail/authorize", "/api/oauth2/gmail/callback",
                                "/api/digital-twin/auth/**"
                        ).permitAll()

                        // Authenticated identity & bank reference
                        .requestMatchers("/api/auth/me").authenticated()

                        // Admin-only aggregated analytics, bank & user management (NO confidential bank data)
                        .requestMatchers("/api/finview/admin/**").hasRole("ADMIN")

                        // Intent Security module (NO ADMIN; MANAGER is read-only)
                        .requestMatchers(HttpMethod.GET, "/api/v1/intent/**")
                            .hasAnyRole("FRAUD_ANALYST", "MANAGER", "AUDITOR")
                        .requestMatchers("/api/v1/intent/**")
                            .hasRole("FRAUD_ANALYST")

                        // Liquidity Optimization module (ADMIN allowed on /api/branches GET & /api/optimize POST for What-If Sandbox)
                        .requestMatchers(HttpMethod.GET, "/api/branches/**")
                            .hasAnyRole("TREASURY_OFFICER", "MANAGER", "AUDITOR", "ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/optimize")
                            .hasAnyRole("TREASURY_OFFICER", "ADMIN")
                        .requestMatchers(HttpMethod.GET,
                                "/api/summary", "/api/forecast",
                                "/api/constraints/**", "/api/history",
                                "/api/optimization/**", "/api/simplex/**")
                            .hasAnyRole("TREASURY_OFFICER", "MANAGER", "AUDITOR")
                        .requestMatchers(
                                "/api/branches/**", "/api/constraints/**",
                                "/api/optimize/**", "/api/optimization/**", "/api/simplex/**")
                            .hasRole("TREASURY_OFFICER")

                        // Financial Digital Twin module (NO ADMIN; MANAGER is read-only)
                        .requestMatchers(HttpMethod.GET, "/api/credit-manager/**")
                            .hasAnyRole("FINANCIAL_ANALYST", "MANAGER", "AUDITOR")
                        .requestMatchers("/api/credit-manager/**")
                            .hasAnyRole("FINANCIAL_ANALYST", "CREDIT_MANAGER")
                        .requestMatchers(HttpMethod.GET,
                                "/api/digital-twins/**", "/api/customers/**",
                                "/api/negotiations/**", "/api/financial-profiles/**", "/api/notifications/**")
                            .hasAnyRole("FINANCIAL_ANALYST", "MANAGER", "AUDITOR", "CUSTOMER")
                        .requestMatchers(
                                "/api/digital-twins/**", "/api/customers/**",
                                "/api/negotiations/**", "/api/financial-profiles/**", "/api/notifications/**")
                            .hasAnyRole("FINANCIAL_ANALYST", "CUSTOMER")

                        // Cross-Border Payment Optimization module (NO ADMIN; MANAGER is read-only)
                        .requestMatchers(HttpMethod.GET, "/api/cross-border/system-health")
                            .hasAnyRole("PAYMENT_FX_OFFICER", "MANAGER", "AUDITOR", "ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/cross-border/**")
                            .hasAnyRole("PAYMENT_FX_OFFICER", "MANAGER", "AUDITOR")
                        .requestMatchers("/api/cross-border/**")
                            .hasRole("PAYMENT_FX_OFFICER")

                        // Shared FinView Platform endpoints (Decision & Monitoring -> ADMIN only; Cross-Border Recommendations -> PAYMENT_FX_OFFICER)
                        .requestMatchers("/api/finview/dashboard")
                            .hasAnyRole("FRAUD_ANALYST", "TREASURY_OFFICER", "FINANCIAL_ANALYST",
                                    "PAYMENT_FX_OFFICER", "MANAGER", "AUDITOR", "CUSTOMER")
                        .requestMatchers(HttpMethod.GET, "/api/finview/audit/**")
                            .hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/finview/recommendations", "/api/finview/recommendations/**")
                            .hasAnyRole("ADMIN", "PAYMENT_FX_OFFICER")
                        .requestMatchers(HttpMethod.POST, "/api/finview/recommendations/*/decide")
                            .hasRole("PAYMENT_FX_OFFICER")
                        .requestMatchers(HttpMethod.GET,
                                "/api/finview/approvals", "/api/finview/approvals/**",
                                "/api/finview/alerts", "/api/finview/alerts/**",
                                "/api/finview/reports", "/api/finview/reports/**")
                            .hasRole("ADMIN")
                        .requestMatchers(
                                "/api/finview/approvals", "/api/finview/approvals/**",
                                "/api/finview/alerts", "/api/finview/alerts/**")
                            .hasRole("ADMIN")

                        .anyRequest().authenticated()
                )
                .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration cfg = new CorsConfiguration();
        cfg.setAllowedOriginPatterns(allowedOrigins);
        cfg.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        cfg.setAllowedHeaders(List.of("*"));
        cfg.setAllowCredentials(true);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", cfg);
        return source;
    }
}
