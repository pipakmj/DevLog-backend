package com.devlog.devlog.auth.service;

import com.devlog.devlog.auth.dto.post.CommentRequest;
import com.devlog.devlog.auth.dto.post.PostRequest;
import com.devlog.devlog.auth.entity.PortfolioEntity;
import com.devlog.devlog.auth.entity.PostEntity;
import com.devlog.devlog.auth.entity.ProjectEntity;
import com.devlog.devlog.auth.entity.UserEntity;
import com.devlog.devlog.global.exception.BusinessException;
import com.devlog.devlog.global.exception.ErrorCode;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.CacheManager;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class ProjectDeletionTest {
    private static final String OWNER = "owner@example.test";
    private static final PageRequest PAGE = PageRequest.of(0, 10);

    @Autowired EntityManager em;
    @Autowired ProjectService projects;
    @Autowired PostService posts;
    @TestBean CacheManager cacheManager;

    static CacheManager cacheManager() {
        return new ConcurrentMapCacheManager();
    }

    private Long projectId;
    private Long otherId;
    private Long postId;

    @BeforeEach
    void setUp() {
        cacheManager.getCacheNames().forEach(name -> cacheManager.getCache(name).clear());
        UserEntity owner = UserEntity.builder().email(OWNER).nickname("Owner").build();
        em.persist(owner);
        ProjectEntity project = ProjectEntity.builder().title("First").userEntity(owner).build();
        ProjectEntity other = ProjectEntity.builder().title("Other").userEntity(owner).build();
        em.persist(project);
        em.persist(other);
        projectId = project.getId();
        otherId = other.getId();
        posts.createPost(OWNER, new PostRequest("TIL", "Body", projectId, "java,sql"));
        postId = posts.getAllPosts(PAGE).getContent().getFirst().getId();
        posts.createPostComment(OWNER, postId, new CommentRequest(null, "Comment"));
        posts.likePost(OWNER, postId);
        reload();
    }

    @Test
    void deletionKeepsPostsAndInteractionsAndInvalidatesCachedResponses() {
        ProjectEntity project = em.find(ProjectEntity.class, projectId);
        PortfolioEntity portfolio = PortfolioEntity.builder().project(project).build();
        em.persist(portfolio);
        posts.createPost(OWNER, new PostRequest("Untagged", "Second", projectId, null));
        posts.createPost(OWNER, new PostRequest("Unaffected", "Third", otherId, null));
        reload();
        assertThat(posts.getDetailPost(postId).getProjectId()).isEqualTo(projectId);
        assertThat(posts.getAllPosts(PAGE).getContent()).extracting("projectName")
                .containsExactlyInAnyOrder("First", "First", "Other");

        projects.deleteProject(projectId, OWNER);
        reload();

        assertThat(em.find(ProjectEntity.class, projectId)).isNull();
        assertThat(em.find(PortfolioEntity.class, portfolio.getId())).isNull();
        assertThat(posts.getAllPosts(PAGE).getContent()).extracting("projectName")
                .containsExactlyInAnyOrder(null, null, "Other");
        var detail = posts.getDetailPost(postId);
        assertThat(detail.getProjectId()).isNull();
        assertThat(detail.getProjectName()).isNull();
        assertThat(detail.getTitle()).isEqualTo("TIL");
        assertThat(detail.getContent()).isEqualTo("Body");
        assertThat(detail.getTags()).containsExactlyInAnyOrder("java", "sql");
        assertThat(posts.getPostComments(postId)).extracting("content").containsExactly("Comment");
        assertThat(posts.likePostStatus(OWNER, postId).isLiked()).isTrue();

        posts.updatePost(OWNER, postId, new PostRequest("Edited", "Updated", null, "java,sql"));
        reload();
        assertThat(posts.getDetailPost(postId).getTitle()).isEqualTo("Edited");
        assertThat(posts.getDetailPost(postId).getProjectId()).isNull();
        posts.updatePost(OWNER, postId, new PostRequest("Edited", "Updated", otherId, "java,sql"));
        reload();
        assertThat(posts.getDetailPost(postId).getProjectId()).isEqualTo(otherId);
    }

    @Test
    void nonOwnerCannotDetachPosts() {
        assertThatThrownBy(() -> projects.deleteProject(projectId, "other@example.test"))
                .isInstanceOfSatisfying(BusinessException.class, ex ->
                        assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.UNAUTHORIZED_PROJECT_ACCESS));
        reload();
        assertThat(em.find(PostEntity.class, postId).getProject().getId()).isEqualTo(projectId);
    }

    private void reload() {
        em.flush();
        em.clear();
    }
}
