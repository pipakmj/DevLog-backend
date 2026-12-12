package com.devlog.devlog.auth.controller;

import com.devlog.devlog.auth.UserRole;
import com.devlog.devlog.auth.entity.UserEntity;
import com.devlog.devlog.auth.repository.UserRepository;
import com.devlog.devlog.auth.service.LoginSessions;
import com.devlog.devlog.auth.service.UserService;
import com.devlog.devlog.global.provider.JwtTokenProvider;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcPrint;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.CacheManager;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@ActiveProfiles("test")
@Transactional
class SessionSecurityTest {
    private static final String EMAIL = "reader@example.test";
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired PasswordEncoder encoder;
    @Autowired UserRepository users;
    @Autowired UserService accounts;
    @Autowired JwtTokenProvider tokens;
    @MockitoBean StringRedisTemplate redis;
    @TestBean CacheManager cacheManager;
    private final Map<String, String> storage = new HashMap<>();
    private ValueOperations<String, String> values;

    @Test
    void anonymousHealthChecksDoNotRequireAUserSession() throws Exception {
        mvc.perform(get("/health")).andExpect(status().isOk()).andExpect(content().string("OK"));
        // Redis is mocked in this suite and returns no PONG.
        mvc.perform(get("/health/ready")).andExpect(status().isServiceUnavailable())
                .andExpect(content().string("UNAVAILABLE"));
    }

    static CacheManager cacheManager() {
        return new ConcurrentMapCacheManager();
    }

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        values = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(values);
        when(values.get(anyString())).thenAnswer(c -> storage.get(c.getArgument(0)));
        doAnswer(c -> {
            storage.put(c.getArgument(0), c.getArgument(1));
            return null;
        }).when(values).set(anyString(), anyString(), eq(LoginSessions.LIFETIME));
        when(redis.delete(anyString())).thenAnswer(c -> storage.remove(c.getArgument(0)) != null);
    }

    private record Session(String bearer, Cookie refresh) {}

    private Session login() throws Exception {
        users.save(UserEntity.builder().email(EMAIL).nickname("Reader").role(UserRole.ROLE_USER)
                .password(encoder.encode("test-password")).build());
        var response = mvc.perform(post("/auth/signin").contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsBytes(Map.of("email", EMAIL, "password", "test-password"))))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", containsString("no-store")))
                .andExpect(jsonPath("$.data.refreshToken").doesNotExist())
                .andExpect(jsonPath("$.data.password").doesNotExist())
                .andExpect(cookie().httpOnly("refreshToken", true))
                .andExpect(cookie().secure("refreshToken", true))
                .andExpect(header().string("Set-Cookie", containsString("SameSite=None")))
                .andReturn().getResponse();
        var refresh = response.getCookie("refreshToken");
        var access = mapper.readTree(response.getContentAsByteArray()).at("/data/accessToken").asText();
        assertThat(refresh).isNotNull();
        assertThat(storage.get("RT:" + EMAIL)).startsWith("sha256:").doesNotContain(refresh.getValue());
        assertThat(tokens.readAccess(access)).isPresent();
        assertThat(tokens.readRefreshSubject(access)).isEmpty();
        assertThat(tokens.readAccess(refresh.getValue())).isEmpty();
        return new Session("Bearer " + access, refresh);
    }

    @Test
    void approvedFrontendCanSendCredentialedRequests() throws Exception {
        String frontend = "https://dev-log-frontend-eob7.vercel.app";
        mvc.perform(options("/auth/refresh").header("Origin", frontend)
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", frontend))
                .andExpect(header().string("Access-Control-Allow-Credentials", "true"));
        mvc.perform(options("/auth/refresh").header("Origin", "https://unrelated.example")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isForbidden());
    }

    @Test
    void publicReadsAreSeparateFromPrivateListsAndWrites() throws Exception {
        mvc.perform(get("/api/project/all")).andExpect(status().isOk());
        mvc.perform(get("/api/posts")).andExpect(status().isOk());
        mvc.perform(get("/api/project/mine")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/project/mine/post")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/user/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/users")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/posts")).andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/project/1")).andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void administratorCanReadDashboardLists() throws Exception {
        mvc.perform(get("/api/admin/users")).andExpect(status().isOk());
    }

    @Test
    void userCanRefreshButCannotAccessAdminAndLogoutEndsSession() throws Exception {
        Session session = login();
        mvc.perform(get("/api/user/me").header("Authorization", session.bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.email").value(EMAIL));
        mvc.perform(get("/api/project/mine").header("Authorization", session.bearer())).andExpect(status().isOk());
        mvc.perform(get("/api/admin/users").header("Authorization", session.bearer())).andExpect(status().isForbidden());
        mvc.perform(post("/auth/refresh").cookie(session.refresh()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.access_token").isNotEmpty());
        mvc.perform(post("/auth/signout").header("Authorization", session.bearer()))
                .andExpect(status().isOk()).andExpect(cookie().maxAge("refreshToken", 0))
                .andExpect(cookie().secure("refreshToken", true))
                .andExpect(cookie().httpOnly("refreshToken", true))
                .andExpect(header().string("Set-Cookie", containsString("SameSite=None")));
        assertSessionClosed(session);
    }

    @Test
    void passwordResetEndsSession() throws Exception {
        Session session = login();
        when(values.getAndDelete("devlog:password-reset:reset-test")).thenReturn(EMAIL);
        accounts.resetPassword("reset-test", "changed-password");
        assertSessionClosed(session);
    }

    @Test
    void aNewSessionReplacesThePreviousOne() throws Exception {
        Session session = login();
        accounts.saveRefreshToken(EMAIL, tokens.createRefreshToken(EMAIL));
        assertSessionClosed(session);
    }

    private void assertSessionClosed(Session session) throws Exception {
        mvc.perform(get("/api/user/me").header("Authorization", session.bearer())).andExpect(status().isUnauthorized());
        mvc.perform(post("/auth/refresh").cookie(session.refresh())).andExpect(status().isUnauthorized());
    }
}
