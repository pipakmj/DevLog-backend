package com.devlog.devlog.global.controller;

import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class HealthControllerTest {
    private final JdbcTemplate database = mock(JdbcTemplate.class);
    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    private final HealthController controller = new HealthController(database, redis);

    @Test
    void livenessDoesNotQueryExternalServices() {
        assertThat(controller.healthCheck()).isEqualTo("OK");
        verifyNoInteractions(database, redis);
    }

    @Test
    void reusesRecentReadinessWithoutExposingDiagnostics() {
        when(database.queryForObject("SELECT 1", Integer.class)).thenReturn(1);
        RedisConnection connection = mock(RedisConnection.class);
        when(connection.ping()).thenReturn("PONG");
        when(redis.execute(any(RedisCallback.class))).thenAnswer(inv ->
                inv.<RedisCallback<String>>getArgument(0).doInRedis(connection));
        assertThat(controller.readiness().getBody()).isEqualTo("READY");
        assertThat(controller.readiness().getStatusCode().value()).isEqualTo(200);
        assertThat(controller.readiness().getHeaders().getCacheControl()).isEqualTo("no-store");
        verify(database).queryForObject("SELECT 1", Integer.class);
        verify(connection).ping();
    }

    @Test
    void databaseFailureDoesNotDiscloseTheException() {
        when(database.queryForObject("SELECT 1", Integer.class)).thenThrow(new IllegalStateException("private details"));
        assertThat(controller.readiness().getStatusCode().value()).isEqualTo(503);
        assertThat(controller.readiness().getBody()).isEqualTo("UNAVAILABLE");
        verifyNoInteractions(redis);
    }

    @Test
    void missingRedisResponseIsUnhealthy() {
        when(database.queryForObject("SELECT 1", Integer.class)).thenReturn(1);
        assertThat(controller.readiness().getStatusCode().value()).isEqualTo(503);
    }
}
