package com.devlog.devlog.auth.dto.user;

import com.devlog.devlog.auth.entity.UserEntity;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserResponse {
    private int id;
    private String email;
    private String nickname;
    private String bio;
    private String github_url;
    private String role;
    private String accessToken;

    public static UserResponse from(String email, String nickname) {
        return UserResponse.builder()
                .email(email)
                .nickname(nickname)
                .build();
    }

    public static UserResponse loginSuccess(UserEntity user, String accessToken) {
        return UserResponse.builder()
                .id(user.getId())
                .email(user.getEmail())
                .nickname(user.getNickname())
                .role(user.getRole().name())
                .accessToken(accessToken)
                .build();
    }

    public static UserResponse getUserInfoResponse(UserEntity userEntity) {
        return UserResponse.builder()
                .id(userEntity.getId())
                .email(userEntity.getEmail())
                .nickname(userEntity.getNickname())
                .bio(userEntity.getBio())
                .github_url(userEntity.getGithub_url())
                .build();
    }
}
