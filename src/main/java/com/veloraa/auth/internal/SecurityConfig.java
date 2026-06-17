package com.veloraa.auth.internal;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfigurationSource;

/**
 * Stateless JWT security. CSRF is disabled (no server sessions; the refresh cookie
 * is SameSite-scoped). Auth endpoints, the legacy leads proxy, and health are
 * public; everything else under /api requires a valid access token.
 */
@Configuration
@EnableWebSecurity
class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http,
                                            JwtAuthenticationFilter jwtAuthenticationFilter,
                                            RestAuthenticationEntryPoint authenticationEntryPoint,
                                            CorsConfigurationSource corsConfigurationSource) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .cors(cors -> cors.configurationSource(corsConfigurationSource))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/auth/google", "/api/v1/auth/google/callback").permitAll()
                        // Email + password auth (registration, login, email verification, password reset).
                        // change-password and profile updates fall through to authenticated().
                        .requestMatchers(HttpMethod.POST,
                                "/api/v1/auth/register",
                                "/api/v1/auth/login",
                                "/api/v1/auth/verify-email",
                                "/api/v1/auth/resend-verification",
                                "/api/v1/auth/forgot-password",
                                "/api/v1/auth/reset-password").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/inbox/gmail/callback").permitAll()
                        // Razorpay calls this server-to-server (no user); it's HMAC-signature verified.
                        .requestMatchers(HttpMethod.POST, "/api/v1/billing/webhook").permitAll()
                        // Public proposal view (the share link a user sends their client).
                        .requestMatchers(HttpMethod.GET, "/api/v1/p/*").permitAll()
                        // Public pricing catalog + active offer (the marketing landing page).
                        .requestMatchers(HttpMethod.GET, "/api/v1/subscription/plans").permitAll()
                        // MCP server self-authenticates via a PAT in the Authorization header.
                        .requestMatchers(HttpMethod.POST, "/api/v1/mcp").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/token/refresh", "/api/v1/auth/logout").permitAll()
                        .requestMatchers("/actuator/health", "/actuator/health/**", "/actuator/info").permitAll()
                        .anyRequest().authenticated())
                .exceptionHandling(ex -> ex.authenticationEntryPoint(authenticationEntryPoint))
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    /** BCrypt for password storage. Cost 10 (default) is a good balance for an interactive login. */
    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
