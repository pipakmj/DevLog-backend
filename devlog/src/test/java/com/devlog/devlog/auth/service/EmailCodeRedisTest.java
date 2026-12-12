package com.devlog.devlog.auth.service;

import com.devlog.devlog.global.common.ValificationCodeGenerator;
import com.devlog.devlog.global.exception.BusinessException;
import com.devlog.devlog.global.exception.ErrorCode;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.serializer.StringRedisSerializer;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static com.devlog.devlog.auth.service.MailService.Purpose.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@EnabledIfEnvironmentVariable(named = "DEVLOG_TEST_REDIS_PORT", matches = "[0-9]+")
class EmailCodeRedisTest {
    private static final String EMAIL = "tester@example.org";
    private static final String REQUESTS = "devlog:{mail}:requests";
    private static final String COOLDOWN = "devlog:{mail}:cooldown:" + EMAIL;
    private static final String SIGNUP_CODE = "devlog:code:SIGNUP:" + EMAIL;
    private static LettuceConnectionFactory connection;
    private StringRedisTemplate redis;
    private MailService mail;
    private EmailCodeService codes;

    @BeforeAll
    static void connect() {
        connection = new LettuceConnectionFactory("127.0.0.1",
                Integer.parseInt(System.getenv("DEVLOG_TEST_REDIS_PORT")));
        connection.afterPropertiesSet();
    }

    @AfterAll
    static void disconnect() {
        connection.destroy();
    }

    @BeforeEach
    void setup() {
        String prefix = "test:" + UUID.randomUUID() + ":";
        redis = new StringRedisTemplate(connection);
        redis.setKeySerializer(new StringRedisSerializer() {
            @Override
            public byte[] serialize(String value) {
                return super.serialize(prefix + value);
            }
        });
        var generator = mock(ValificationCodeGenerator.class);
        when(generator.generate()).thenReturn("012345", "654321");
        mail = mock(MailService.class);
        codes = new EmailCodeService(redis, generator, mail);
    }

    @Test
    void enforcesCooldownPurposeAndOneTimeUse() {
        codes.send(EMAIL, SIGNUP);
        verify(mail).send(EMAIL, "012345", SIGNUP);
        assertThat(redis.getExpire(SIGNUP_CODE, TimeUnit.SECONDS)).isBetween(290L, 300L);
        assertThat(redis.getExpire(COOLDOWN, TimeUnit.SECONDS)).isBetween(50L, 60L);
        assertThatThrownBy(() -> codes.send("TESTER@example.org", SIGNUP))
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.EMAIL_COOLDOWN);
        assertThatThrownBy(() -> codes.verify(EMAIL, "012345", PASSWORD_RESET))
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.INVALID_EMAIL_CODE);
        codes.verify(EMAIL, "012345", SIGNUP);
        assertThatThrownBy(() -> codes.verify(EMAIL, "012345", SIGNUP))
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.INVALID_EMAIL_CODE);
        verifyNoMoreInteractions(mail);
    }

    @Test
    void failedDeliveryNeverCreatesCode() {
        doThrow(new BusinessException(ErrorCode.EMAIL_UNAVAILABLE))
                .when(mail).send(EMAIL, "012345", SIGNUP);
        assertThatThrownBy(() -> codes.send(EMAIL, SIGNUP))
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.EMAIL_UNAVAILABLE);
        assertThat(redis.hasKey(SIGNUP_CODE)).isFalse();
        assertThat(redis.opsForZSet().size(REQUESTS)).isEqualTo(1L);
    }

    @Test
    void resendingReplacesCodeAndFiveWrongAttemptsInvalidateIt() {
        codes.send(EMAIL, PASSWORD_RESET);
        redis.delete(COOLDOWN);
        codes.send(EMAIL, PASSWORD_RESET);
        assertThat(redis.getExpire("devlog:code:PASSWORD_RESET:" + EMAIL)).isBetween(590L, 600L);
        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(() -> codes.verify(EMAIL, "012345", PASSWORD_RESET))
                    .hasFieldOrPropertyWithValue("errorCode", ErrorCode.INVALID_EMAIL_CODE);
        }
        assertThatThrownBy(() -> codes.verify(EMAIL, "654321", PASSWORD_RESET))
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.INVALID_EMAIL_CODE);
    }

    @Test
    void rollingLimitIsSharedAcrossRecipientsAndPurposes() {
        long now = Instant.now().getEpochSecond();
        for (int i = 0; i < 299; i++) {
            redis.opsForZSet().add(REQUESTS, "prior-" + i, now);
        }
        redis.opsForZSet().add(REQUESTS, "expired", now - 86401);
        codes.send(EMAIL, SIGNUP);
        assertThatThrownBy(() -> codes.send("second@example.org", PASSWORD_RESET))
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.EMAIL_LIMIT);
        assertThat(redis.opsForZSet().size(REQUESTS)).isEqualTo(300L);
        verify(mail, times(1)).send(anyString(), anyString(), any());
    }
}
