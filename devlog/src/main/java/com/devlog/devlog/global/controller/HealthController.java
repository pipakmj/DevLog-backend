package com.devlog.devlog.global.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class HealthController {
    private final JdbcTemplate database;
    private final StringRedisTemplate redis;
    private long lastCheck;
    private Boolean ready;
    @GetMapping("/health")
    public String healthCheck() {
        return "OK";
    }

    @GetMapping("/health/ready")
    public ResponseEntity<String> readiness() {
        boolean available = dependenciesReady();
        return ResponseEntity.status(available ? 200 : 503)
                .cacheControl(CacheControl.noStore()).body(available ? "READY" : "UNAVAILABLE");
    }

    // 공개 요청이 몰려도 연결 확인은 한 번만 수행한다. 실패는 다음 재시도 전에 만료된다.
    private synchronized boolean dependenciesReady() {
        if (ready != null && System.nanoTime() - lastCheck <
                java.util.concurrent.TimeUnit.SECONDS.toNanos(ready ? 30 : 5)) {
            return ready;
        }
        try {
            ready = Integer.valueOf(1).equals(database.queryForObject("SELECT 1", Integer.class))
                    && "PONG".equals(redis.execute((RedisCallback<String>) connection -> connection.ping()));
        } catch (RuntimeException unavailable) {
            ready = false;
        }
        lastCheck = System.nanoTime();
        return ready;
    }
}
