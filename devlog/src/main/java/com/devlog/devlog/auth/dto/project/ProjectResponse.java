package com.devlog.devlog.auth.dto.project;

import com.devlog.devlog.auth.entity.ProjectEntity;
import com.devlog.devlog.auth.entity.GitHubRepositories;
import java.util.List;
import lombok.*;
import java.time.LocalDateTime;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectResponse {
    private Long id;
    private int userId;
    private String title;
    private String description;
    private String demoUrl;
    private String githubUrl;
    private String techStack;
    private String myRole;
    private String thumbnail;
    private LocalDateTime createdAt;
    private List<String> githubUrls;

    public ProjectResponse(Long id, int userId, String title, String description, String demoUrl,
                           String githubUrl, String techStack, String myRole, String thumbnail,
                           LocalDateTime createdAt, String extra) {
        this(id, userId, title, description, demoUrl, githubUrl, techStack, myRole, thumbnail,
                createdAt, GitHubRepositories.stored(githubUrl, extra));
    }

    public static ProjectResponse getUserProjectResponse(ProjectEntity projectEntity) {
        return ProjectResponse.builder()
                .id(projectEntity.getId())
                .userId(projectEntity.getUserEntity().getId())
                .title(projectEntity.getTitle())
                .description(projectEntity.getDescription())
                .demoUrl(projectEntity.getDemoUrl())
                .githubUrl(projectEntity.getGithubUrl())
                .githubUrls(projectEntity.getGithubUrls())
                .techStack(projectEntity.getTechStack())
                .myRole(projectEntity.getMyRole())
                .thumbnail(projectEntity.getThumbnail())
                .createdAt(projectEntity.getCreatedAt())
                .build();
    }
}
