package com.veloraa.auth.internal;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

/** Returns RFC 7807 problem+json on unauthenticated access (instead of a login redirect). */
@Component
class RestAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private final ObjectMapper objectMapper;

    RestAuthenticationEntryPoint(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                         AuthenticationException authException) throws IOException {
        response.setStatus(HttpStatus.UNAUTHORIZED.value());
        response.setContentType("application/problem+json");

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("type", "https://docs.veloraa.dev/errors/unauthenticated");
        body.put("title", "Authentication required");
        body.put("status", 401);
        body.put("code", "UNAUTHENTICATED");
        body.put("detail", "Authentication is required to access this resource.");
        objectMapper.writeValue(response.getOutputStream(), body);
    }
}
