package com.devlog.devlog.auth.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "projects")
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class ProjectEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;
    String title;

    @Column(columnDefinition = "TEXT")
    String description;

    String demoUrl;
    String githubUrl;

    @Column(name = "additional_github_urls", columnDefinition = "TEXT")
    String additionalGithubUrls;

    // Only the owner-only draft operations can write this value.
    @com.fasterxml.jackson.annotation.JsonIgnore
    @Column(name = "portfolio_draft", columnDefinition = "TEXT", insertable = false, updatable = false)
    String portfolioDraft;

    public java.util.List<String> getGithubUrls() {
        return GitHubRepositories.stored(githubUrl, additionalGithubUrls);
    }

    @Column(columnDefinition = "TEXT")
    String techStack;

    LocalDateTime createdAt;

    @Column(columnDefinition = "TEXT")
    String myRole;

    String thumbnail;

    boolean hasPortfolio;

    @ManyToOne
    @JoinColumn(name = "userId", referencedColumnName = "id")
    @org.hibernate.annotations.OnDelete(action = org.hibernate.annotations.OnDeleteAction.CASCADE)
    UserEntity userEntity;

    @OneToOne(mappedBy = "project", cascade = CascadeType.ALL, orphanRemoval = true)
    PortfolioEntity portfolioEntity;

}
