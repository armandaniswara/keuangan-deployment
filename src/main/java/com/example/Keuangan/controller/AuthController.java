package com.example.Keuangan.controller;

import com.example.Keuangan.config.JwtTokenProvider;
import com.example.Keuangan.dto.AuthRequest;
import com.example.Keuangan.dto.AuthResponse;
import com.example.Keuangan.dto.LoginRequest;
import com.example.Keuangan.entity.User;
import com.example.Keuangan.repository.UserRepository;
import com.example.Keuangan.service.TokenBlacklistService;
import com.example.Keuangan.service.UserService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final UserRepository userRepository;
    private final UserService userService;
    private final JwtTokenProvider jwtTokenProvider;
    private final TokenBlacklistService tokenBlacklistService;

    public AuthController(UserRepository userRepository, UserService userService, JwtTokenProvider jwtTokenProvider,
                          TokenBlacklistService tokenBlacklistService) {
        this.userRepository = userRepository;
        this.userService = userService;
        this.jwtTokenProvider = jwtTokenProvider;
        this.tokenBlacklistService = tokenBlacklistService;
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        User user = userRepository.findActiveMember(request.getUsername())
                .orElseThrow(() -> new RuntimeException("User tidak ditemukan"));

        if (!userService.verifyLogin(request.getPassword(), user.getPassword())) {
            throw new RuntimeException("Password salah");
        }

        String token = jwtTokenProvider.generateToken(user);
        String refreshToken = jwtTokenProvider.generateRefreshToken(user);

        return ResponseEntity.ok(AuthResponse.of(token, refreshToken, user.getId(), user.getUsername()));
    }

    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody AuthRequest request) {
        if (userRepository.existsByUsernameIgnoreCase(request.getUsername())) {
            throw new RuntimeException("Username sudah terdaftar");
        }
        if (userRepository.existsByEmailIgnoreCase(request.getEmail())) {
            throw new RuntimeException("Email sudah terdaftar");
        }

        User user = new User();
        user.setUsername(request.getUsername());
        user.setEmail(request.getEmail());
        user.setPassword(request.getPassword());

        User savedUser = userService.register(user);

        String token = jwtTokenProvider.generateToken(savedUser);
        String refreshToken = jwtTokenProvider.generateRefreshToken(savedUser);

        return ResponseEntity.ok(AuthResponse.of(token, refreshToken, savedUser.getId(), savedUser.getUsername()));
    }

    @PostMapping("/refresh")
    public ResponseEntity<AuthResponse> refreshToken(@RequestHeader("Authorization") String authHeader) {
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            throw new RuntimeException("Refresh token tidak valid");
        }

        String refreshToken = authHeader.substring(7);

        if (!jwtTokenProvider.validateRefreshToken(refreshToken)
                || !tokenBlacklistService.consumeRefreshToken(refreshToken, jwtTokenProvider.getRefreshTokenExpirationMs())) {
            return ResponseEntity.status(401).build();
        }

        String username = jwtTokenProvider.getUsernameFromToken(refreshToken);
        User user = userRepository.findActiveMember(username)
                .orElseThrow(() -> new RuntimeException("User tidak ditemukan"));

        String newToken = jwtTokenProvider.generateToken(user);
        String newRefreshToken = jwtTokenProvider.generateRefreshToken(user);

        return ResponseEntity.ok(AuthResponse.of(newToken, newRefreshToken, user.getId(), user.getUsername()));
    }

    @GetMapping("/me")
    public ResponseEntity<AuthResponse> me() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            return ResponseEntity.status(401).build();
        }

        String username = auth.getName();
        User user = userRepository.findActiveMember(username)
                .orElseThrow(() -> new RuntimeException("User tidak ditemukan"));

        return ResponseEntity.ok(AuthResponse.of(null, null, user.getId(), user.getUsername()));
    }

    @PostMapping("/logout")
    public ResponseEntity<?> logout(@RequestHeader("Authorization") String authHeader) {
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return ResponseEntity.badRequest().body("Token tidak valid");
        }

        String token = authHeader.substring(7);

        // Blacklist access token
        tokenBlacklistService.blacklistToken(token, jwtTokenProvider.getAccessTokenExpirationMs());

        // Also blacklist refresh token if provided in body (optional)
        // For now, just blacklist the access token

        return ResponseEntity.ok("Logout berhasil");
    }
}
