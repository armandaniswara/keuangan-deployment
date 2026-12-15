package com.example.Keuangan.service;

import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

@Service
public class TokenBlacklistService {

    private static final String BLACKLIST_PREFIX = "token:blacklist:";
    private final RedisTemplate<String, Object> redisTemplate;

    public TokenBlacklistService(RedisTemplate<String, Object> redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    public void blacklistToken(String token, long expirationMillis) {
        String key = BLACKLIST_PREFIX + fingerprint(token);
        long ttlSeconds = Math.max(1, expirationMillis / 1000);
        redisTemplate.opsForValue().set(key, "revoked", ttlSeconds, TimeUnit.SECONDS);
    }

    public boolean isBlacklisted(String token) {
        String key = BLACKLIST_PREFIX + fingerprint(token);
        return Boolean.TRUE.equals(redisTemplate.hasKey(key));
    }

    public boolean consumeRefreshToken(String token, long ttlMillis) {
        return Boolean.TRUE.equals(redisTemplate.opsForValue().setIfAbsent(
                "refresh:used:" + fingerprint(token), "used", Duration.ofMillis(ttlMillis)));
    }

    private static String fingerprint(String token) {
        try {
            var bytes = token.getBytes(java.nio.charset.StandardCharsets.UTF_8);
            return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
