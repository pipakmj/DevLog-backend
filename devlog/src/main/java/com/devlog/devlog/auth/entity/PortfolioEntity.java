package com.devlog.devlog.auth.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

@Entity
// An edit concurrent with revocation must never write back stale sharing flags.
@DynamicUpdate
@Table(name = "portfolios")
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class PortfolioEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(length = 120)
    private String portfolioTitle;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "template_id", length = 16)
    private PortfolioTemplate templateId;

    public PortfolioTemplate getTemplateId() {
        return templateId == null ? PortfolioTemplate.BASIC : templateId;
    }

    @com.fasterxml.jackson.annotation.JsonIgnore
    @Column(name = "view_counts", columnDefinition = "TEXT", updatable = false, insertable = false)
    private String viewCounts;

    public String displayTitle() {
        return portfolioTitle == null || portfolioTitle.isBlank() ? project.getTitle() : portfolioTitle;
    }

    private String overview;
    private String roles;
    private String projectPeriod;
    private String teamSize;
    private String primaryRole;
    @Column(columnDefinition = "TEXT")
    private String techStackJson;
    @Column(columnDefinition = "TEXT")
    private String featuresJson;
    @Column(columnDefinition = "TEXT")
    private String troubleshootsJson;
    private String metrics;
    @Column(columnDefinition = "TEXT")
    private String imagesJson;
    private String status;
    @CreationTimestamp
    private LocalDateTime createdAt;
    @UpdateTimestamp
    private LocalDateTime updatedAt;
    private boolean isPublic;
    @Column(unique = true)
    private String shareToken;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "projectId")
    private ProjectEntity project;
}
