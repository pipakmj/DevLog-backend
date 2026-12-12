package com.devlog.devlog.auth.repository;

import com.devlog.devlog.auth.dto.project.ProjectResponse;
import com.devlog.devlog.auth.entity.ProjectEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ProjectRepository extends JpaRepository<ProjectEntity, Long> {
    // 목록에는 소유자 ID만 필요하다. 사용자와 포트폴리오 전체를 로드하지 않는다.
    String SUMMARY = """
            select new com.devlog.devlog.auth.dto.project.ProjectResponse(
                p.id, p.userEntity.id, p.title, p.description, p.demoUrl, p.githubUrl,
                p.techStack, p.myRole, p.thumbnail, p.createdAt, p.additionalGithubUrls)
            from ProjectEntity p
            """;

    @Query(SUMMARY)
    Slice<ProjectResponse> findSummaries(Pageable pageable);

    @Query(SUMMARY + "where p.userEntity.id = :userId")
    Slice<ProjectResponse> findSummariesByUserId(@Param("userId") int userId, Pageable pageable);

    @Query(SUMMARY + "where p.userEntity.id = :userId")
    List<ProjectResponse> findSummariesByUserId(@Param("userId") int userId);

    @Query(SUMMARY + "where p.id = :id")
    Optional<ProjectResponse> findSummaryById(@Param("id") Long id);

    @Query(value = "SELECT portfolio_draft FROM projects WHERE id = :id FOR UPDATE", nativeQuery = true)
    Optional<String> lockDraft(@Param("id") Long projectId);

    @org.springframework.data.jpa.repository.Modifying
    @Query(value = "UPDATE projects SET portfolio_draft = :draft WHERE id = :id", nativeQuery = true)
    int writeDraft(@Param("id") Long projectId, @Param("draft") String draft);

    // PortfolioBuilderService 용 (전체 페이지 수 포함)
    @Query("SELECT p FROM ProjectEntity p WHERE p.userEntity.id = :userId")
    Page<ProjectEntity> findPageByUserEntityId(@Param("userId") int userId, Pageable pageable);
}
