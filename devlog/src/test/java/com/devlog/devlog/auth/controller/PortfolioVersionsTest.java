package com.devlog.devlog.auth.controller;

import com.devlog.devlog.auth.dto.portfolio.FeatureDTO;
import com.devlog.devlog.auth.dto.portfolio.ImageDTO;
import com.devlog.devlog.auth.dto.portfolio.PortfolioImageDTO;
import com.devlog.devlog.auth.dto.portfolio.request.CreatePortfolioRequest;
import com.devlog.devlog.auth.dto.portfolio.response.PortfolioVersion;
import com.devlog.devlog.auth.entity.*;
import com.devlog.devlog.auth.service.PortfolioService;
import com.devlog.devlog.auth.service.PortfolioViews;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class PortfolioVersionsTest {
    private static final String OWNER = "writer@example.test";
    private static final String OTHER = "other@example.test";
    @Autowired EntityManager em;
    @Autowired MockMvc mvc;
    @Autowired PortfolioService service;
    @Autowired PortfolioViews views;
    @Autowired ObjectMapper mapper;
    private Long projectId;
    private Long id;
    private String version;
    private String url;

    private CreatePortfolioRequest content(String name) {
        return CreatePortfolioRequest.builder().portfolioTitle(name).projectId(projectId)
                .draftVersion(version).overview("내용 " + name).templateId(PortfolioTemplate.CAREER)
                .status("COMPLETED").roles("서버").techStack(List.of("Java"))
                .features(List.of(new FeatureDTO("검색", "태그 검색"))).troubleshoots(List.of())
                .images(PortfolioImageDTO.builder().ui(List.of(new ImageDTO("https://example.test/a", name))).build())
                .build();
    }

    @BeforeEach void create() throws Exception {
        var owner = UserEntity.builder().nickname("Owner").email(OWNER).build();
        em.persist(owner);
        em.persist(UserEntity.builder().nickname("Reader").email(OTHER).build());
        var project = ProjectEntity.builder().title("Atlas").userEntity(owner).build();
        em.persist(project);
        projectId = project.getId();
        version = "";
        var saved = service.createPortfolio(OWNER, content("첫 버전"));
        id = saved.getPortfolioId();
        version = saved.getDraftVersion();
        url = "/api/portfolios/" + id + "/versions";
        var portfolio = em.find(PortfolioEntity.class, id);
        portfolio.setPublic(true);
        portfolio.setShareToken("public-link");
        reload();
    }

    private void reload() {
        em.flush();
        em.clear();
    }

    private void publish(String title) throws Exception {
        var response = service.updatePortfolio(OWNER, id, content(title).toBuilder()
                .templateId(PortfolioTemplate.TECHNICAL).build());
        version = response.getDraftVersion();
        reload();
    }

    @Test void archivesExistingSavedCopyAndRestoresPrivatelyIncludingTemplateAndImages() throws Exception {
        String first = service.listVersions(OWNER, id).getFirst().id();
        publish("공개 유지");
        views.record(id, "public-link");
        version = service.saveDraft(OWNER, projectId, content("개인 편집").toBuilder().status("DRAFT").build());
        reload();
        var publishedAt = service.getPortfolio(OWNER, id).getUpdatedAt();
        mvc.perform(get(url).with(user(OWNER))).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].kind").value("CURRENT"))
                .andExpect(jsonPath("$.data[1].id").value(first))
                .andExpect(jsonPath("$.data[1].kind").value("SAVED"))
                .andExpect(jsonPath("$.data[1].content.shareToken").doesNotExist());
        mvc.perform(post(url + "/" + first + "/restore").with(user(OWNER))
                        .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(Map.of("draftVersion", version))))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.data.content.portfolioTitle").value("첫 버전"))
                .andExpect(jsonPath("$.data.content.images.ui[0].description").value("첫 버전"))
                .andExpect(jsonPath("$.data.content.templateId").value("CAREER"))
                .andExpect(jsonPath("$.data.content.status").value("DRAFT"));
        reload();
        var current = service.getProjectPortfolio(OWNER, projectId).getDraft();
        assertThat(current.version()).isNotEqualTo(version);
        assertThat(current.content().getPortfolioTitle()).isEqualTo("첫 버전");
        var before = service.listVersions(OWNER, id).get(1);
        assertThat(before.kind()).isEqualTo(PortfolioVersion.Kind.BEFORE_RESTORE);
        assertThat(before.content().getPortfolioTitle()).isEqualTo("개인 편집");
        assertThat(before.content().getDraftVersion()).isNull();
        assertThat(service.getSharePortfolio("public-link").getProjectName()).isEqualTo("공개 유지");
        assertThat(service.getPortfolio(OWNER, id).getUpdatedAt()).isEqualTo(publishedAt);
        assertThat(views.report(id, OWNER).total()).isOne();
        assertThat(mapper.writeValueAsString(service.getSharePortfolio("public-link")))
                .doesNotContain("개인 편집", "첫 버전", "version_history", "versions");
        service.restoreVersion(OWNER, id, before.id(), current.version());
        reload();
        assertThat(service.getProjectPortfolio(OWNER, projectId).getDraft().content().getPortfolioTitle()).isEqualTo("개인 편집");
    }

    @Test void repeatedSavesAndDraftAutosavesDoNotFillTheHistory() throws Exception {
        publish("두 번째");
        publish("두 번째");
        version = service.saveDraft(OWNER, projectId, content("private"));
        reload();
        assertThat(service.listVersions(OWNER, id)).hasSize(2);
        publish("세 번째");
        publish("두 번째");
        assertThat(service.listVersions(OWNER, id)).extracting(v -> v.content().getPortfolioTitle())
                .containsExactly("두 번째", "세 번째", "첫 버전");
    }

    @Test void retainsTenPreviousVersionsAndNeverReusesAnExpiredPosition() throws Exception {
        String first = service.listVersions(OWNER, id).getFirst().id();
        for (int i = 1; i <= 12; i++) publish("V" + i);
        var items = service.listVersions(OWNER, id);
        assertThat(items).hasSize(11);
        assertThat(items.getLast().content().getPortfolioTitle()).isEqualTo("V2");
        mvc.perform(post(url + "/" + first + "/restore").with(user(OWNER))
                        .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsBytes(Map.of("draftVersion", version))))
                .andExpect(status().isNotFound());
        assertThat(service.getProjectPortfolio(OWNER, projectId).getDraft().content()).isNull();
    }

    @Test void anotherTabCannotReplaceNewerWork() throws Exception {
        String first = service.listVersions(OWNER, id).getFirst().id();
        publish("현재");
        service.saveDraft(OWNER, projectId, content("다른 탭"));
        reload();
        mvc.perform(post(url + "/" + first + "/restore").with(user(OWNER))
                        .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsBytes(Map.of("draftVersion", version))))
                .andExpect(status().isConflict());
        assertThat(service.getProjectPortfolio(OWNER, projectId).getDraft().content().getPortfolioTitle()).isEqualTo("다른 탭");
        assertThat(service.listVersions(OWNER, id)).hasSize(2);
    }

    @Test void publicPortfolioHistoryRequiresItsOwner() throws Exception {
        mvc.perform(get(url)).andExpect(status().isUnauthorized());
        mvc.perform(get(url).with(user(OTHER))).andExpect(status().isForbidden());
        mvc.perform(post(url + "/any/restore").with(user(OTHER))
                        .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isForbidden());
    }
}
