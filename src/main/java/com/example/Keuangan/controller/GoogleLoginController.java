package com.example.Keuangan.controller;

import com.example.Keuangan.config.JwtTokenProvider;
import com.example.Keuangan.dto.AuthResponse;
import com.example.Keuangan.service.GoogleMembers;
import com.example.Keuangan.service.GoogleIdentity;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/auth/google")
public class GoogleLoginController {
    private final GoogleIdentity google;
    private final GoogleMembers members;
    private final JwtTokenProvider tokens;

    public record Request(@NotBlank @Size(max=8192) String credential) {}

    @GetMapping("/config")
    public Map<String,String> config() {
        return Map.of("clientId",google.clientId());
    }

    @PostMapping(consumes = "application/json")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody Request request) {
        var member = google.verify(request.credential()).flatMap(members::connect);
        if (member.isEmpty()) return ResponseEntity.status(403).build();
        var user = member.get();
        return ResponseEntity.ok(AuthResponse.of(tokens.generateToken(user), tokens.generateRefreshToken(user),
                user.getId(),user.getUsername()));
    }
}
