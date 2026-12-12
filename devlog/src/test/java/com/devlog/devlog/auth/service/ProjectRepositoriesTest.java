package com.devlog.devlog.auth.service;

import com.devlog.devlog.auth.dto.project.ProjectRequest;
import com.devlog.devlog.auth.entity.PortfolioEntity;
import com.devlog.devlog.auth.entity.PortfolioTemplate;
import com.devlog.devlog.auth.entity.UserEntity;
import com.devlog.devlog.auth.entity.ProjectEntity;
import com.devlog.devlog.global.exception.BusinessException;
import com.devlog.devlog.auth.dto.portfolio.request.CreatePortfolioRequest;
import com.devlog.devlog.auth.dto.portfolio.FeatureDTO;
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
    @Autowired PortfolioViews views;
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
        assertThat(portfolios.getSharePortfolio("sample").getTemplateId()).isEqualTo(PortfolioTemplate.BASIC);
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

    private CreatePortfolioRequest content(long projectId, String title, String revision) {
        return content(projectId, title, revision, null);
    }

    private CreatePortfolioRequest content(long projectId, String title, String revision, PortfolioTemplate template) {
        return CreatePortfolioRequest.builder().projectId(projectId).portfolioTitle(title).templateId(template)
                .draftVersion(revision).overview("Overview").roles("Role").techStack(List.of("Java"))
                .features(List.of(new FeatureDTO("Feature", "Details"))).troubleshoots(List.of())
                .status("COMPLETED").build();
    }

    @Test void templateFollowsThePrivateDraftUntilPublishAndSurvivesLegacyEdits() throws Exception {
        long id = create();
        assertThat(portfolios.getProjectPortfolio(OWNER, id).getPortfolio().getTemplateId())
                .isEqualTo(PortfolioTemplate.BASIC);
        var saved = portfolios.createPortfolio(OWNER, content(id, "Atlas", "", PortfolioTemplate.CAREER));
        Long portfolioId = saved.getPortfolioId();
        var entity = em.find(PortfolioEntity.class, portfolioId);
        entity.setPublic(true);
        entity.setShareToken("public");
        em.flush();
        em.clear();
        var edited = content(id, "Private", saved.getDraftVersion(), PortfolioTemplate.TECHNICAL);
        String version = portfolios.saveDraft(OWNER, id, edited);
        em.clear();
        var loaded = portfolios.getProjectPortfolio(OWNER, id);
        assertThat(loaded.getDraft().content().getTemplateId()).isEqualTo(PortfolioTemplate.TECHNICAL);
        assertThat(loaded.getPortfolio().getTemplateId()).isEqualTo(PortfolioTemplate.CAREER);
        assertThat(portfolios.getSharePortfolio("public").getTemplateId()).isEqualTo(PortfolioTemplate.CAREER);
        portfolios.updatePortfolio(OWNER, portfolioId, content(id, "Atlas", version, PortfolioTemplate.TECHNICAL));
        em.flush();
        em.clear();
        assertThat(portfolios.getSharePortfolio("public").getTemplateId()).isEqualTo(PortfolioTemplate.TECHNICAL);
        portfolios.updatePortfolio(OWNER, portfolioId, content(id, "Old client", null));
        assertThat(portfolios.getSharePortfolio("public").getTemplateId()).isEqualTo(PortfolioTemplate.TECHNICAL);
        portfolios.updatePortfolio(OWNER, portfolioId, content(id, "Reset", null, PortfolioTemplate.BASIC));
        assertThat(portfolios.getSharePortfolio("public").getTemplateId()).isEqualTo(PortfolioTemplate.BASIC);
    }

    @Test void privateDraftSurvivesReloadAndRemainsSeparateFromPublicTitle() throws Exception {
        long id = create();
        var saved = portfolios.createPortfolio(OWNER, content(id, "  Launch  ", ""));
        var entity = em.find(PortfolioEntity.class, saved.getPortfolioId());
        entity.setPublic(true);
        entity.setShareToken("sample");
        em.flush();
        em.clear();
        var next = content(id, "Private edit", saved.getDraftVersion());
        String version = portfolios.saveDraft(OWNER, id, next);
        em.clear();
        var result = portfolios.getProjectPortfolio(OWNER, id);
        assertThat(result.getDraft().content().getPortfolioTitle()).isEqualTo("Private edit");
        assertThat(result.getPortfolio().getPortfolioTitle()).isEqualTo("Launch");
        assertThat(portfolios.getSharePortfolio("sample").getProjectName()).isEqualTo("Launch");
        assertThat(projects.getDetailProject(id).getTitle()).isEqualTo("Atlas");
        portfolios.updatePortfolio(OWNER, saved.getPortfolioId(), content(id, " ", version));
        em.flush();
        em.clear();
        assertThat(portfolios.getSharePortfolio("sample").getProjectName()).isEqualTo("Atlas");
        assertThat(portfolios.getProjectPortfolio(OWNER, id).getDraft().content()).isNull();
        assertThatThrownBy(() -> portfolios.saveDraft(OWNER, id, next)).isInstanceOf(BusinessException.class);
    }

    @Test void rejectsUnauthorizedDraftPreviewAndOversizedTitle() {
        long id = create();
        var input = content(id, "Edit", "");
        assertThatThrownBy(() -> portfolios.saveDraft("other@example.test", id, input))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> portfolios.preview("other@example.test", input))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> portfolios.createPortfolio(OWNER, content(id, "a".repeat(121), "")))
                .isInstanceOf(BusinessException.class);
    }

    @Test void countsOnlyPublicLoadsWithoutTouchingTheLastEditTime() throws Exception {
        long id = create();
        var saved = portfolios.createPortfolio(OWNER, content(id, "First", ""));
        Long portfolioId = saved.getPortfolioId();
        var entity = em.find(PortfolioEntity.class, portfolioId);
        entity.setShareToken("test");
        em.flush();
        views.record(portfolioId, "test");
        entity.setPublic(true);
        em.flush();
        em.clear();
        var edited = em.find(PortfolioEntity.class, portfolioId).getUpdatedAt();
        views.record(portfolioId, "other");
        views.record(portfolioId, "test");
        views.record(portfolioId, "test");
        em.clear();
        var report = views.report(portfolioId, OWNER);
        assertThat(report.days()).hasSize(30);
        assertThat(report.today()).isEqualTo(2L);
        assertThat(report.total()).isEqualTo(2L);
        assertThat(em.find(PortfolioEntity.class, portfolioId).getUpdatedAt()).isEqualTo(edited);
        assertThatThrownBy(() -> views.report(portfolioId, "other@example.test"))
                .isInstanceOf(BusinessException.class);
    }

    @Test void dailyWindowDropsOldBucketsWithoutLosingLifetimeTotal() {
        var counts = new PortfolioViews.Counts(9, java.util.Map.of("2024-11-30", 9L));
        var day = java.time.LocalDate.parse("2025-01-02");
        var updated = counts.add(day);
        assertThat(updated.days()).hasSize(1);
        assertThat(updated.report(day).total()).isEqualTo(10L);
        assertThat(updated.report(day.plusDays(1)).today()).isZero();
    }
}
