package com.devlog.devlog.auth.repository;

import com.devlog.devlog.auth.dto.post.PostDetailResponse;
import com.devlog.devlog.auth.dto.post.PostResponse;
import com.devlog.devlog.auth.entity.PostEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface PostRepository extends JpaRepository<PostEntity, Long> {
    @Query(value = """
            select new com.devlog.devlog.auth.dto.post.PostResponse(
                p.id, p.title, u.nickname, p.created_at, p.views, project.title)
            from PostEntity p join p.user u left join p.project project
            """, countQuery = "select count(p) from PostEntity p")
    Page<PostResponse> findSummaries(Pageable pageable);

    interface PortfolioPost {
        Long getId();
        String getTitle();
        String getExcerpt();
    }

    // A bounded projection for drafting. Do not fetch comments or increment the detail view count.
    @Query("""
            select p.id as id, p.title as title, substring(p.content, 1, 2000) as excerpt
            from PostEntity p
            where p.project.id = :projectId and p.user.id = :userId
            order by p.created_at desc, p.id desc
            """)
    List<PortfolioPost> findPortfolioPosts(@Param("projectId") Long projectId,
                                           @Param("userId") int userId, Pageable page);

    interface PostTag {
        Long getPostId();
        String getName();
    }

    @Query("select p.id as postId, t.name as name from PostEntity p join p.tags t where p.id in :ids")
    List<PostTag> findTagsByPostIds(@Param("ids") Collection<Long> ids);

    @Query("""
            select new com.devlog.devlog.auth.dto.post.PostDetailResponse(
                p.id, p.title, p.content, u.nickname, p.created_at, project.title, project.id, p.views)
            from PostEntity p join p.user u left join p.project project where p.id = :id
            """)
    Optional<PostDetailResponse> findDetailedById(@Param("id") Long id);

    @Modifying
    @Query("update PostEntity p set p.views = p.views + 1 where p.id = :id")
    int incrementViews(@Param("id") Long id);

    @Query("select p.views from PostEntity p where p.id = :id")
    int findViewCount(@Param("id") Long id);

    @Modifying(flushAutomatically = true)
    @Query("update PostEntity p set p.project = null where p.project.id = :projectId")
    void detachFromProject(@Param("projectId") Long projectId);
}
