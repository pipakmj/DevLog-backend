package com.devlog.devlog.auth.service;

import com.devlog.devlog.auth.service.MailService.Purpose;
import com.devlog.devlog.global.common.ValificationCodeGenerator;
import com.devlog.devlog.global.exception.BusinessException;
import com.devlog.devlog.global.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class EmailCodeService {
    private final StringRedisTemplate redis;
    private final ValificationCodeGenerator generator;
    private final MailService mail;

    // Both keys use one Redis hash slot. Reserve before calling Brevo, including
    // ambiguous timeouts, so concurrent requests cannot overspend the free quota.
    private static final DefaultRedisScript<Long> RESERVE = new DefaultRedisScript<>("""
            local now = tonumber(ARGV[1])
            if redis.call('EXISTS', KEYS[2]) == 1 then return -1 end
            redis.call('ZREMRANGEBYSCORE', KEYS[1], '-inf', now - 86400)
            if redis.call('ZCARD', KEYS[1]) >= 300 then return 0 end
            redis.call('ZADD', KEYS[1], now, ARGV[2])
            redis.call('EXPIRE', KEYS[1], 86400)
            redis.call('SET', KEYS[2], '1', 'EX', 60)
            return 1
            """, Long.class);

    private static final DefaultRedisScript<Long> STORE = new DefaultRedisScript<>("""
            redis.call('HSET', KEYS[1], 'code', ARGV[1], 'remaining', 5)
            return redis.call('EXPIRE', KEYS[1], ARGV[2])
            """, Long.class);

    private static final DefaultRedisScript<Long> CONSUME = new DefaultRedisScript<>("""
            local code = redis.call('HGET', KEYS[1], 'code')
            if not code then return 0 end
            if code == ARGV[1] then
                redis.call('DEL', KEYS[1])
                return 1
            end
            if redis.call('HINCRBY', KEYS[1], 'remaining', -1) <= 0 then
                redis.call('DEL', KEYS[1])
            end
            return 0
            """, Long.class);

    public void send(String email, Purpose purpose) {
        String cooldown = "devlog:{mail}:cooldown:" + email.toLowerCase(Locale.ROOT);
        Long reserved = redis.execute(RESERVE, List.of("devlog:{mail}:requests", cooldown),
                Long.toString(Instant.now().getEpochSecond()), UUID.randomUUID().toString());
        if (Long.valueOf(-1).equals(reserved)) {
            throw new BusinessException(ErrorCode.EMAIL_COOLDOWN);
        }
        if (!Long.valueOf(1).equals(reserved)) {
            throw new BusinessException(ErrorCode.EMAIL_LIMIT);
        }

        String code = generator.generate();
        mail.send(email, code, purpose);
        Long stored = redis.execute(STORE, List.of(codeKey(email, purpose)), code,
                Long.toString(purpose.lifetime.toSeconds()));
        if (!Long.valueOf(1).equals(stored)) {
            throw new BusinessException(ErrorCode.EMAIL_UNAVAILABLE);
        }
    }

    public void verify(String email, String code, Purpose purpose) {
        Long consumed = redis.execute(CONSUME, List.of(codeKey(email, purpose)), code);
        if (!Long.valueOf(1).equals(consumed)) {
            throw new BusinessException(ErrorCode.INVALID_EMAIL_CODE);
        }
    }

    private static String codeKey(String email, Purpose purpose) {
        return "devlog:code:" + purpose.name() + ":" + email;
    }
}
