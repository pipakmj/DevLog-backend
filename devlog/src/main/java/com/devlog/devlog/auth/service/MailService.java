package com.devlog.devlog.auth.service;

import com.devlog.devlog.global.exception.BusinessException;
import com.devlog.devlog.global.exception.ErrorCode;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.time.Duration;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
public class MailService {
    private static final String ENDPOINT = "https://api.brevo.com/v3/smtp/email";
    private final RestClient brevoClient;
    private final String apiKey;
    private final String sender;

    public enum Purpose {
        SIGNUP("회원가입", Duration.ofMinutes(5)),
        PASSWORD_RESET("비밀번호 재설정", Duration.ofMinutes(10));

        final String label;
        final Duration lifetime;

        Purpose(String label, Duration lifetime) {
            this.label = label;
            this.lifetime = lifetime;
        }
    }

    public MailService(RestClient brevoClient,
                       @Value("${devlog.mail.api-key}") String apiKey,
                       @Value("${devlog.mail.sender}") String sender) {
        this.brevoClient = brevoClient;
        this.apiKey = apiKey.strip();
        this.sender = sender.strip();
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Receipt(String messageId) {}

    public void send(String email, String code, Purpose purpose) {
        if (apiKey.isBlank() || sender.isBlank()) {
            throw new BusinessException(ErrorCode.EMAIL_UNAVAILABLE);
        }

        String text = """
                DevLog %s 인증 코드

                %s

                %d분 안에 화면에 이 코드를 입력해 주세요.
                코드를 다른 사람에게 알려주지 마세요.
                직접 요청하지 않으셨다면 이 메일을 무시해 주세요.
                """.formatted(purpose.label, code, purpose.lifetime.toMinutes());

        var body = Map.of(
                "sender", Map.of("name", "DevLog", "email", sender),
                "to", List.of(Map.of("email", email)),
                "subject", "[DevLog] " + purpose.label + " 인증 코드",
                "textContent", text
        );

        try {
            var response = brevoClient.post().uri(ENDPOINT)
                    .header("api-key", apiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .toEntity(Receipt.class);
            Receipt receipt = response.getBody();
            if (response.getStatusCode() != HttpStatus.CREATED
                    || receipt == null || !StringUtils.hasText(receipt.messageId())) {
                throw new BusinessException(ErrorCode.EMAIL_UNAVAILABLE);
            }
        } catch (RestClientResponseException ex) {
            // Never log a provider response body, the recipient, credentials or the code.
            log.warn("Brevo rejected a verification request (HTTP {})", ex.getStatusCode().value());
            if (ex.getStatusCode().value() == 429) {
                throw new BusinessException(ErrorCode.EMAIL_LIMIT);
            }
            throw new BusinessException(ErrorCode.EMAIL_UNAVAILABLE);
        } catch (RestClientException ex) {
            log.warn("Brevo verification request failed ({})", ex.getClass().getSimpleName());
            throw new BusinessException(ErrorCode.EMAIL_UNAVAILABLE);
        }
    }
}
