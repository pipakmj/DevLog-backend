package com.devlog.devlog.global.provider;

import com.devlog.devlog.auth.UserRole;
import com.devlog.devlog.auth.entity.UserEntity;
import com.devlog.devlog.auth.service.LoginSessions;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.JwtParser;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;
import java.util.UUID;

@Component
public class JwtTokenProvider {
    private static final Duration ACCESS_LIFETIME = Duration.ofMinutes(15);
    private final Key key;
    private final JwtParser parser;

    public record Access(String email, UserRole role, String sessionId) {}

    public JwtTokenProvider(@Value("${SECRET_KEY}") String secretKey) {
        key = Keys.hmacShaKeyFor(secretKey.getBytes(StandardCharsets.UTF_8));
        parser = Jwts.parserBuilder().setSigningKey(key).build();
    }

    public String createAccessToken(UserEntity user, String refreshToken) {
        Instant now = Instant.now();
        return Jwts.builder().setSubject(user.getEmail())
                .claim("token_use", "access")
                .claim("role", user.getRole().name())
                .claim("sid", LoginSessions.id(refreshToken))
                .setIssuedAt(Date.from(now))
                .setExpiration(Date.from(now.plus(ACCESS_LIFETIME)))
                .signWith(key, SignatureAlgorithm.HS512).compact();
    }

    public String createRefreshToken(String email) {
        Instant now = Instant.now();
        return Jwts.builder().setSubject(email).setId(UUID.randomUUID().toString())
                .claim("token_use", "refresh")
                .setIssuedAt(Date.from(now))
                .setExpiration(Date.from(now.plus(LoginSessions.LIFETIME)))
                .signWith(key, SignatureAlgorithm.HS512).compact();
    }

    public Optional<Access> readAccess(String token) {
        return verified(token).flatMap(claims -> {
            if (!"access".equals(claims.get("token_use")) ||
                    !(claims.get("role") instanceof String role) ||
                    !(claims.get("sid") instanceof String sid) || sid.isBlank()) {
                return Optional.empty();
            }
            try {
                return Optional.of(new Access(claims.getSubject(), UserRole.valueOf(role), sid));
            } catch (IllegalArgumentException invalidRole) {
                return Optional.empty();
            }
        });
    }

    public Optional<String> readRefreshSubject(String token) {
        return verified(token)
                .filter(c -> !c.containsKey("role") && !c.containsKey("sid"))
                // 이전 쿠키에도 서명, 만료, Redis 세션 일치 검사를 모두 적용한다.
                .filter(c -> "refresh".equals(c.get("token_use")) || !c.containsKey("token_use"))
                .map(Claims::getSubject);
    }

    private Optional<Claims> verified(String token) {
        if (token == null || token.isBlank()) return Optional.empty();
        try {
            var signed = parser.parseClaimsJws(token);
            Claims claims = signed.getBody();
            if (!SignatureAlgorithm.HS512.getValue().equals(signed.getHeader().getAlgorithm()) ||
                    claims.getExpiration() == null || claims.getSubject() == null || claims.getSubject().isBlank()) {
                return Optional.empty();
            }
            return Optional.of(claims);
        } catch (JwtException | IllegalArgumentException invalidToken) {
            return Optional.empty();
        }
    }
}
