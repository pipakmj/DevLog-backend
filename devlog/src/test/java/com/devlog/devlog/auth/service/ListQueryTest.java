package com.devlog.devlog.auth.service;

import com.devlog.devlog.auth.dto.project.ProjectRequest;
import com.devlog.devlog.auth.entity.PostEntity;
import com.devlog.devlog.auth.entity.ProjectEntity;
import com.devlog.devlog.auth.entity.TagEntity;
import com.devlog.devlog.auth.entity.UserEntity;
import jakarta.persistence.EntityManager;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.CacheManager;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@SpringBootTest(properties = {
        "spring.jpa.properties.hibernate.generate_statistics=true",
        "spring.jpa.properties.hibernate.query.fail_on_pagination_over_collection_fetch=true",
        "spring.jpa.show-sql=false"
})
@ActiveProfiles("test")
@Transactional
class ListQueryTest {
    @Autowired EntityManager em;
    @Autowired ProjectService projects;
    @Autowired PostService posts;
    @TestBean CacheManager cacheManager;
    @MockitoBean StringRedisTemplate redis;

    static CacheManager cacheManager() {
        return new ConcurrentMapCacheManager();
    }

    private Statistics stats;
    private Long lastPostId;
    private Long lastProjectId;

    @BeforeEach
    void seed() {
        stats = em.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();
        cacheManager.getCacheNames().forEach(name -> cacheManager.getCache(name).clear());
        TagEntity tag = TagEntity.builder().name("shared").build();
        em.persist(tag);
        for (int n = 0; n < 12; n++) {
            UserEntity user = UserEntity.builder().nickname("Author " + n).email("u" + n + "@example.test").build();
            em.persist(user);
            ProjectEntity project = ProjectEntity.builder().userEntity(user).title("Project " + n)
                    .createdAt(LocalDateTime.of(2026, 1, 1, n, 0)).build();
            em.persist(project);
            TagEntity unique = TagEntity.builder().name("tag" + n).build();
            em.persist(unique);
            PostEntity post = PostEntity.builder().title("Post " + n).content("Body " + n)
                    .user(user).project(n == 0 ? null : project).build();
            if (n > 0) {
                post.getTags().add(tag);
                post.getTags().add(unique);
            }
            em.persist(post);
            lastPostId = post.getId();
            lastProjectId = project.getId();
        }
        em.flush();
        reset();
    }

    private void reset() {
        em.clear();
        stats.clear();
    }

    @Test
    void paginatedReadsUseBoundedQueriesAndCacheIdenticalRequests() {
        var page = PageRequest.of(0, 10, Sort.by("id").descending());
        var list = posts.getAllPosts(page);
        // Page content, count and the tags for this page.
        assertThat(stats.getPrepareStatementCount()).isLessThanOrEqualTo(3);
        assertThat(list.getContent()).hasSize(10);
        assertThat(list.getTotalElements()).isEqualTo(12);
        assertThat(list.getContent().getFirst().getTags()).containsExactlyInAnyOrder("shared", "tag11");
        assertThat(list.getContent().getFirst().getAuthor()).isEqualTo("Author 11");
        assertThat(list.getContent().getFirst().getProjectName()).isEqualTo("Project 11");
        reset();
        posts.getAllPosts(page);
        assertThat(stats.getPrepareStatementCount()).isZero();
        reset();
        var slice = projects.getAllProjects(PageRequest.of(0, 9, Sort.by("createdAt").descending()));
        assertThat(stats.getPrepareStatementCount()).isOne();
        assertThat(slice.isHasNext()).isTrue();
        assertThat(slice.getContent()).hasSize(9);
        assertThat(slice.getContent().getFirst().getTitle()).isEqualTo("Project 11");
        reset();
        assertThat(posts.getDetailPost(lastPostId).getContent()).isEqualTo("Body 11");
        assertThat(stats.getPrepareStatementCount()).isLessThanOrEqualTo(2);
        reset();
        assertThat(projects.getDetailProject(lastProjectId).getTitle()).isEqualTo("Project 11");
        assertThat(stats.getPrepareStatementCount()).isOne();
    }

    @Test
    void pageSizeSortAndOwnerAreIsolatedAndDetachedPostsRemainVisible() {
        var asc = PageRequest.of(0, 1, Sort.by("id"));
        var desc = PageRequest.of(0, 1, Sort.by("id").descending());
        var two = PageRequest.of(0, 2, Sort.by("id"));
        var first = posts.getAllPosts(asc).getContent().getFirst();
        assertThat(first.getTitle()).isEqualTo("Post 0");
        assertThat(first.getTags()).isEmpty();
        assertThat(first.getProjectName()).isNull();
        assertThat(posts.getAllPosts(desc).getContent().getFirst().getTitle()).isEqualTo("Post 11");
        assertThat(posts.getAllPosts(two).getContent()).hasSize(2);
        assertThat(posts.getAllPosts(PageRequest.of(8, 2)).getContent()).isEmpty();
        assertThat(projects.getAllProjects(asc).getContent().getFirst().getTitle()).isEqualTo("Project 0");
        assertThat(projects.getAllProjects(desc).getContent().getFirst().getTitle()).isEqualTo("Project 11");
        assertThat(projects.getAllProjects(two).getContent()).hasSize(2);
        assertThat(projects.getAllProjects(PageRequest.of(1, 9)).isHasNext()).isFalse();
        assertThat(projects.getUserProjects("u1@example.test", asc).getContent().getFirst().getTitle())
                .isEqualTo("Project 1");
        assertThat(projects.getUserProjects("u2@example.test", asc).getContent().getFirst().getTitle())
                .isEqualTo("Project 2");
        assertThat(projects.getUserProjectsToPost("u3@example.test")).extracting("title")
                .containsExactly("Project 3");
    }

    @Test
    @SuppressWarnings("unchecked")
    void viewCountIsRefreshedAfterOneIncrementAndDuplicatesDoNotHitTheDatabase() {
        ValueOperations<String, String> values = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(values);
        when(values.setIfAbsent("post_view:" + lastPostId + ":visitor", "viewed", 24, TimeUnit.HOURS))
                .thenReturn(true, false);
        assertThat(posts.getDetailPost(lastPostId).getViews()).isZero();
        reset();
        assertThat(posts.updatePostViewCount(lastPostId, "visitor")).isOne();
        reset();
        assertThat(posts.getDetailPost(lastPostId).getViews()).isOne();
        reset();
        assertThat(posts.updatePostViewCount(lastPostId, "visitor")).isNull();
        assertThat(posts.getDetailPost(lastPostId).getViews()).isOne();
        assertThat(stats.getPrepareStatementCount()).isZero();
    }

    @Test
    void renamingAProjectInvalidatesBothPostCaches() {
        var page = PageRequest.of(0, 1, Sort.by("id").descending());
        posts.getAllPosts(page);
        posts.getDetailPost(lastPostId);
        projects.updateProject(lastProjectId, "u11@example.test", ProjectRequest.builder().title("New").build());
        em.flush();
        reset();
        assertThat(posts.getAllPosts(page).getContent().getFirst().getProjectName()).isEqualTo("New");
        assertThat(posts.getDetailPost(lastPostId).getProjectName()).isEqualTo("New");
    }
}
