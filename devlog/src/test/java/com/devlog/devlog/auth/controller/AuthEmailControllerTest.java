package com.devlog.devlog.auth.controller;

import com.devlog.devlog.auth.service.UserService;
import com.devlog.devlog.global.exception.BusinessException;
import com.devlog.devlog.global.exception.ErrorCode;
import com.devlog.devlog.global.exception.GlobalExceptionHandler;
import com.devlog.devlog.global.provider.JwtTokenProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AuthEmailControllerTest {
    private final UserService users = mock(UserService.class);
    private MockMvc mvc;

    @BeforeEach
    void setup() {
        mvc = MockMvcBuilders.standaloneSetup(new AuthController(users, mock(JwtTokenProvider.class)))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @ParameterizedTest
    @ValueSource(strings = {"/auth/signup/send-code", "/auth/password/forgot"})
    void invalidRecipientsAreRejectedBeforeMail(String path) throws Exception {
        mvc.perform(post(path).param("email", "not-an-email"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value("ERROR"));
        mvc.perform(post(path)).andExpect(status().isBadRequest());
        verifyNoInteractions(users);
    }

    @Test
    void recipientsCanBeSentInTheFormBodyWithoutQueryParameters() throws Exception {
        String email = "dev+check@example.org";
        for (String path : new String[] {"/auth/signup/send-code", "/auth/password/forgot"}) {
            mvc.perform(post(path).contentType(MediaType.APPLICATION_FORM_URLENCODED)
                            .formField("email", email))
                    .andExpect(status().isOk())
                    .andExpect(result -> org.assertj.core.api.Assertions.assertThat(
                            result.getRequest().getQueryString()).isNull());
        }
        verify(users).signUpSendCode(email);
        verify(users).forgotPassword(email);
    }

    @Test
    void providerRejectionIsNotASuccessResponse() throws Exception {
        doThrow(new BusinessException(ErrorCode.EMAIL_UNAVAILABLE))
                .when(users).signUpSendCode("user@example.org");
        mvc.perform(post("/auth/signup/send-code").param("email", "user@example.org"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.data").value("MAIL-003"));
        doThrow(new BusinessException(ErrorCode.EMAIL_COOLDOWN))
                .when(users).forgotPassword("user@example.org");
        mvc.perform(post("/auth/password/forgot").param("email", "user@example.org"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.data").value("MAIL-001"));
    }

    @Test
    void rejectedPasswordCodeReturnsAnErrorInsteadOfAnEmptyToken() throws Exception {
        when(users.validateCode("user@example.org", "012345"))
                .thenThrow(new BusinessException(ErrorCode.INVALID_EMAIL_CODE));
        mvc.perform(post("/auth/password/code").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"user@example.org","code":"012345"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value("ERROR"))
                .andExpect(jsonPath("$.data").value("AUTH-009"));
    }
}
