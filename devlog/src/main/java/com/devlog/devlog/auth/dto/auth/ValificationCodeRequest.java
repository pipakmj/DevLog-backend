package com.devlog.devlog.auth.dto.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Getter;

@Getter
public class ValificationCodeRequest {
    @NotBlank(message = "인증코드는 필수 입력 항목입니다.")
    @Pattern(regexp = "[0-9]{6}", message = "인증 코드는 숫자 6자리입니다.")
    private String code;
    @NotBlank(message = "이메일은 필수 입력 항목입니다.")
    @Email(message = "유효한 이메일 형식이 아닙니다.")
    private String email;
}
