package com.devlog.devlog.auth.repository;

import com.devlog.devlog.auth.entity.PortfolioEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface PortfolioRepository extends JpaRepository<PortfolioEntity, Long> {
    Optional<PortfolioEntity> findByProjectId(Long projectId);
    Optional<PortfolioEntity> findByShareToken(String shareToken);

    // Update the link in one statement without touching content, edited time, history or views.
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            UPDATE portfolios SET is_public = :active, share_token = :token
            WHERE id = :id AND is_public = :oldActive
              AND (share_token = :oldToken OR (share_token IS NULL AND :oldToken IS NULL))
            """, nativeQuery = true)
    int changeShare(@Param("id") Long id, @Param("oldActive") boolean oldActive,
                    @Param("oldToken") String oldToken, @Param("active") boolean active,
                    @Param("token") String token);
}
