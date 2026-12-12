package com.devlog.devlog.auth.service;

import com.devlog.devlog.global.exception.BusinessException;
import com.devlog.devlog.global.exception.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.net.SocketTimeoutException;

import static com.devlog.devlog.auth.service.MailService.Purpose.*;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class MailServiceTest {
    private static final String ENDPOINT = "https://api.brevo.com/v3/smtp/email";
    private MockRestServiceServer server;
    private RestClient client;
    private MailService mail;

    @BeforeEach
    void setup() {
        var builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        client = builder.build();
        mail = new MailService(client, "test-key", "sender@example.org");
    }

    @ParameterizedTest
    @CsvSource({"SIGNUP, 회원가입, 5분", "PASSWORD_RESET, 비밀번호 재설정, 10분"})
    void requiresProviderReceipt(MailService.Purpose purpose, String label, String ttl) {
        server.expect(requestTo(ENDPOINT))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("api-key", "test-key"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.sender.email").value("sender@example.org"))
                .andExpect(jsonPath("$.to.length()").value(1))
                .andExpect(jsonPath("$.to[0].email").value("recipient@example.org"))
                .andExpect(jsonPath("$.subject").value(containsString(label)))
                .andExpect(jsonPath("$.textContent").value(containsString("012345")))
                .andExpect(jsonPath("$.textContent").value(containsString(ttl)))
                .andRespond(withStatus(HttpStatus.CREATED).contentType(MediaType.APPLICATION_JSON)
                        .body("{\"messageId\":\"mock-id\"}"));

        mail.send("recipient@example.org", "012345", purpose);
        server.verify();
    }

    @ParameterizedTest
    @CsvSource({"401, EMAIL_UNAVAILABLE", "403, EMAIL_UNAVAILABLE", "429, EMAIL_LIMIT",
                "503, EMAIL_UNAVAILABLE", "200, EMAIL_UNAVAILABLE", "201, EMAIL_UNAVAILABLE"})
    void rejectsFailureOrMissingReceipt(int httpStatus, ErrorCode error) {
        server.expect(requestTo(ENDPOINT)).andRespond(withStatus(HttpStatus.valueOf(httpStatus))
                .contentType(MediaType.APPLICATION_JSON).body("{\"message\":\"private provider detail\"}"));
        assertThatThrownBy(() -> mail.send("recipient@example.org", "012345", SIGNUP))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", error)
                .hasMessage(error.getMessage());
        server.verify();
    }

    @Test
    void doesNotRetryAmbiguousTimeout() {
        server.expect(requestTo(ENDPOINT)).andRespond(withException(new SocketTimeoutException()));
        assertThatThrownBy(() -> mail.send("recipient@example.org", "012345", PASSWORD_RESET))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.EMAIL_UNAVAILABLE);
        server.verify();
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void missingConfigurationMakesNoRequest(boolean missingKey) {
        MailService unconfigured = new MailService(client,
                missingKey ? "" : "test-key", missingKey ? "sender@example.org" : " ");
        assertThatThrownBy(() -> unconfigured.send("recipient@example.org", "012345", SIGNUP))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.EMAIL_UNAVAILABLE);
        server.verify();
    }
}
