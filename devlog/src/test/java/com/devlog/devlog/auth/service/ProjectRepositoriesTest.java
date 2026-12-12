package com.devlog.devlog.auth.service;

import com.devlog.devlog.auth.dto.project.ProjectRequest;
import com.devlog.devlog.auth.entity.PortfolioEntity;
import com.devlog.devlog.auth.entity.UserEntity;
import com.devlog.devlog.auth.entity.ProjectEntity;
import com.devlog.devlog.global.exception.BusinessException;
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

import java.util.List;

import static org.assertj.core.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class ProjectRepositoriesTest {
    static final String OWNER = "owner@example.test";
    static final String WEB = "https://github.com/example/front";
    static final String API = "https://github.com/example/server";
    @Autowired EntityManager em;
    @Autowired ProjectService projects;
    @Autowired PortfolioService portfolios;
    @TestBean CacheManager cacheManager;
    static CacheManager cacheManager() { return new ConcurrentMapCacheManager(); }

    @BeforeEach void prepare() {
        cacheManager.getCacheNames().forEach(name -> cacheManager.getCache(name).clear());
        em.persist(UserEntity.builder().email(OWNER).nickname("Owner").build());
    }

    private long create() {
        return projects.createProject(OWNER, ProjectRequest.builder().title("Atlas")
                .githubUrls(List.of(WEB + ".git", API + "/")).build()).getId();
    }

    @Test void roundTripsOrderedRepositoriesAndPublishesOnlyTheLinkedProject() {
        long id = create();
        em.persist(PortfolioEntity.builder().project(em.find(ProjectEntity.class, id)).isPublic(true)
                .shareToken("sample").imagesJson("{}").featuresJson("[]").techStackJson("[]")
                .troubleshootsJson("[]").build());
        em.flush();
        em.clear();
        assertThat(projects.getDetailProject(id).getGithubUrl()).isEqualTo(WEB);
        assertThat(projects.getAllProjects(PageRequest.of(0, 10)).getContent().getFirst().getGithubUrls())
                .containsExactly(WEB, API);
        assertThat(portfolios.getSharePortfolio("sample").getGithubUrls()).containsExactly(WEB, API);
        projects.updateProject(id, OWNER, ProjectRequest.builder().githubUrls(List.of(API, WEB)).build());
        assertThat(projects.getDetailProject(id).getGithubUrl()).isEqualTo(API);
        assertThat(portfolios.getSharePortfolio("sample").getGithubUrls()).containsExactly(API, WEB);
        projects.updateProject(id, OWNER, ProjectRequest.builder().githubUrls(List.of()).build());
        assertThat(projects.getDetailProject(id).getGithubUrls()).isEmpty();
        assertThat(projects.getDetailProject(id).getGithubUrl()).isNull();
    }

    @Test void legacyClientsRetainAdditionalRepositories() {
        long id = create();
        projects.updateProject(id, OWNER, ProjectRequest.builder().title("Rename").build());
        projects.updateProject(id, OWNER, ProjectRequest.builder().githubUrl(WEB).build());
        assertThat(projects.getDetailProject(id).getGithubUrls()).containsExactly(WEB, API);
        var legacy = projects.createProject(OWNER, ProjectRequest.builder().githubUrl(WEB).build());
        assertThat(legacy.getGithubUrls()).containsExactly(WEB);
    }

    @Test void rejectsInvalidOrDuplicateRepositoriesAndNonOwnerEdits() {
        long id = create();
        for (String invalid : List.of("https://example.test/account/app", WEB + "/issues",
                "https://github.com/owner/..", "https://github.com/Example/Front.git", WEB + "?key=value")) {
            var request = ProjectRequest.builder().githubUrls(List.of(WEB, invalid)).build();
            assertThatThrownBy(() -> projects.updateProject(id, OWNER, request)).isInstanceOf(BusinessException.class);
        }
        var remove = ProjectRequest.builder().githubUrls(List.of()).build();
        assertThatThrownBy(() -> projects.updateProject(id, "other@example.test", remove))
                .isInstanceOf(BusinessException.class);
    }
}
