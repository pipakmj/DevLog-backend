package com.devlog.devlog.auth.service;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;

@Service
@RequiredArgsConstructor
public class LoginSessions {
    public static final Duration LIFETIME = Duration.ofDays(14);
    private static final String PREFIX = "sha256:";
    private final StringRedisTemplate redis;

    public void save(String email, String refreshToken) {
        redis.opsForValue().set(key(email), PREFIX + id(refreshToken), LIFETIME);
    }

    public boolean isCurrent(String email, String sessionId) {
        if (sessionId == null || sessionId.isBlank()) return false;
        String stored = redis.opsForValue().get(key(email));
        if (stored == null) return false;
        // 이전 버전에서 발급한 갱신 쿠키는 남은 만료 시간까지만 호환한다.
        String expected = stored.startsWith(PREFIX) ? stored.substring(PREFIX.length()) : id(stored);
        return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                sessionId.getBytes(StandardCharsets.UTF_8));
    }

    public void revoke(String email) {
        redis.delete(key(email));
    }

    private String key(String email) {
        return "RT:" + email;
    }

    public static String id(String refreshToken) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(refreshToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
