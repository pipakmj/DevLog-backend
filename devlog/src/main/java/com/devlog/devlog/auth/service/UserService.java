package com.devlog.devlog.auth.service;

import com.devlog.devlog.auth.UserRole;
import com.devlog.devlog.auth.dto.auth.SignInRequest;
import com.devlog.devlog.auth.dto.auth.SignUpRequest;
import com.devlog.devlog.auth.dto.user.UpdateUserInfoRequest;
import com.devlog.devlog.auth.entity.UserEntity;
import com.devlog.devlog.auth.repository.UserRepository;
import com.devlog.devlog.auth.service.MailService.Purpose;
import com.devlog.devlog.global.exception.BusinessException;
import com.devlog.devlog.global.exception.ErrorCode;
import com.devlog.devlog.global.provider.JwtTokenProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtTokenProvider;
    private final EmailCodeService emailCodes;
    private final StringRedisTemplate redisTemplate;
    private static final String RESET_TOKEN_PREFIX = "devlog:password-reset:";

    @Transactional
    public void signUp(SignUpRequest request) {
        if (userRepository.existsByEmail(request.getEmail())) {
            throw new BusinessException(ErrorCode.DUPLICATE_EMAIL);
        }

        String verified = redisTemplate.opsForValue().get(request.getEmail() + "_VERIFIED");
        if (!"true".equals(verified)) {
            throw new BusinessException(ErrorCode.EMAIL_NOT_VERIFIED);
        }

        UserEntity user = UserEntity.builder()
                .email(request.getEmail())
                .password(passwordEncoder.encode(request.getPassword()))
                .nickname(request.getNickname())
                .bio(request.getBio())
                .github_url(request.getGithub_url())
                .role(UserRole.ROLE_USER)
                .created_at(LocalDateTime.now())
                .updated_at(LocalDateTime.now())
                .build();

        userRepository.save(user);
        redisTemplate.delete(request.getEmail() + "_VERIFIED");
    }

    public void signUpSendCode(String email) {
        if (userRepository.existsByEmail(email)) {
            throw new BusinessException(ErrorCode.DUPLICATE_EMAIL);
        }
        emailCodes.send(email, Purpose.SIGNUP);
    }

    public Boolean signUpVerifyCode(String email, String code) {
        emailCodes.verify(email, code, Purpose.SIGNUP);
        redisTemplate.opsForValue().set(email + "_VERIFIED", "true", 30, TimeUnit.MINUTES);
        return true;
    }

    public UserEntity signIn(SignInRequest request) {
        UserEntity user = userRepository.findByEmail(request.getEmail())
                .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));

        if (!passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            throw new BusinessException(ErrorCode.INVALID_PASSWORD);
        }
        return user;
    }

    public void forgotPassword(String email) {
        UserEntity user = userRepository.findByEmail(email)
                .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));
        emailCodes.send(user.getEmail(), Purpose.PASSWORD_RESET);
    }

    public String validateCode(String email, String code) {
        UserEntity user = userRepository.findByEmail(email)
                .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));
        emailCodes.verify(user.getEmail(), code, Purpose.PASSWORD_RESET);
        String token = UUID.randomUUID().toString();
        redisTemplate.opsForValue().set(RESET_TOKEN_PREFIX + token, user.getEmail(), 10, TimeUnit.MINUTES);
        return token;
    }

    @Transactional
    public void resetPassword(String token, String newPassword) {
        String email = redisTemplate.opsForValue().getAndDelete(RESET_TOKEN_PREFIX + token);
        if (email == null) {
            throw new BusinessException(ErrorCode.INVALID_TOKEN);
        }
        UserEntity user = userRepository.findByEmail(email)
                .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));
        user.setPassword(passwordEncoder.encode(newPassword));
        userRepository.save(user);
    }

    public void signOut(String email) {
        redisTemplate.delete("RT:" + email);
    }

    public void saveRefreshToken(String email, String refreshToken) {
        redisTemplate.opsForValue().set("RT:" + email, refreshToken, 14, TimeUnit.DAYS);
    }

    public String refreshAccessToken(String refreshToken) {
        if (!jwtTokenProvider.validateToken(refreshToken)) {
            throw new BusinessException(ErrorCode.INVALID_TOKEN);
        }
        String useremail = jwtTokenProvider.getUserId(refreshToken);
        if (useremail == null) {
            throw new BusinessException(ErrorCode.INVALID_TOKEN);
        }
        String savedRefreshToken = redisTemplate.opsForValue().get("RT:" + useremail);
        if (savedRefreshToken == null || !savedRefreshToken.equals(refreshToken)) {
            throw new BusinessException(ErrorCode.EXPIRED_TOKEN);
        }
        return jwtTokenProvider.createAccessToken(useremail);
    }

    @Transactional(readOnly = true)
    public UserEntity getUserInfo(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));
    }

    @Transactional
    public void updateUserInfo(String email, UpdateUserInfoRequest request) {
        UserEntity user = userRepository.findByEmail(email)
                .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));

        user.setNickname(request.getNickname());
        user.setBio(request.getBio());
        user.setGithub_url(request.getGithub_url());
        user.setUpdated_at(LocalDateTime.now());

        userRepository.save(user);
    }
}
