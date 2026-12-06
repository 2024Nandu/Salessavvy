package com.example.demo.controller;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.demo.dto.LoginRequest;
import com.example.demo.entity.User;
import com.example.demo.service.AuthService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    // Read from Render environment variables, fallback to null for localhost
    @Value("${COOKIE_DOMAIN:#{null}}")
    private String cookieDomain;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody LoginRequest loginRequest, HttpServletResponse response) {
        try {
            User user = authService.authenticate(loginRequest.getUsername(), loginRequest.getPassword());
            String token = authService.generateToken(user);

            // ✅ Build the cross-domain cookie
            ResponseCookie.ResponseCookieBuilder cookieBuilder = ResponseCookie.from("authToken", token)
                    .httpOnly(true)
                    .secure(true)           // MUST be true for SameSite=None
                    .sameSite("None")       // MUST be None for Vercel -> Render
                    .path("/")
                    .maxAge(Duration.ofDays(1));

            // Only set the domain if it is provided (Production).
            // If null (Localhost), it will automatically default to localhost.
            if (cookieDomain != null && !cookieDomain.isEmpty()) {
                cookieBuilder.domain(cookieDomain);
            }

            response.addHeader(HttpHeaders.SET_COOKIE, cookieBuilder.build().toString());

            Map<String, Object> responseBody = new HashMap<>();
            responseBody.put("message", "Login successful");
            responseBody.put("role", user.getRole().name());
            responseBody.put("username", user.getUsername());

            return ResponseEntity.ok(responseBody);

        } catch (RuntimeException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", e.getMessage()));
        }
    }

    @PostMapping("/logout")
    public ResponseEntity<Map<String, String>> logout(HttpServletRequest request, HttpServletResponse response) {
        try {
            User user = (User) request.getAttribute("authenticatedUser");
            if (user != null) {
                authService.logout(user);
            }

            // ✅ Delete the cookie
            ResponseCookie.ResponseCookieBuilder cookieBuilder = ResponseCookie.from("authToken", "")
                    .httpOnly(true)
                    .secure(true)
                    .sameSite("None")
                    .path("/")
                    .maxAge(0); // Expire immediately

            if (cookieDomain != null && !cookieDomain.isEmpty()) {
                cookieBuilder.domain(cookieDomain);
            }

            response.addHeader(HttpHeaders.SET_COOKIE, cookieBuilder.build().toString());

            Map<String, String> responseBody = new HashMap<>();
            responseBody.put("message", "Logout successful");
            return ResponseEntity.ok(responseBody);
        } catch (RuntimeException e) {
            return ResponseEntity.status(500).body(Map.of("message", "Logout failed"));
        }
    }
}