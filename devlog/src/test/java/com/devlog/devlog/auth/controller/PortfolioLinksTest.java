package com.devlog.devlog.auth.controller;

import com.devlog.devlog.auth.dto.portfolio.FeatureDTO;
import com.devlog.devlog.auth.dto.portfolio.request.CreatePortfolioRequest;
import com.devlog.devlog.auth.entity.PortfolioEntity;
import com.devlog.devlog.auth.entity.ProjectEntity;
import com.devlog.devlog.auth.entity.UserEntity;
import com.devlog.devlog.auth.repository.PortfolioRepository;
import com.devlog.devlog.auth.service.PortfolioService;
import com.devlog.devlog.auth.service.PortfolioViews;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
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
class PortfolioLinksTest {
    static final String OWNER = "writer@example.test";
    static final String OTHER = "other@example.test";
    static final String OLD = "pf_a1b2c3d4";
    static final String PUBLIC = "/api/portfolios/share/";
    @Autowired EntityManager em;
    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mvc;
    @Autowired PortfolioService portfolios;
    @Autowired PortfolioViews views;
    @Autowired PortfolioRepository repository;
    @Autowired ObjectMapper mapper;
    private Long projectId;
    private Long id;
    private String url;

    @BeforeEach void create() throws Exception {
        var owner = UserEntity.builder().nickname("Owner").email(OWNER).build();
        em.persist(owner);
        em.persist(UserEntity.builder().nickname("Reader").email(OTHER).build());
        var project = ProjectEntity.builder().title("Atlas").userEntity(owner).build();
        em.persist(project);
        projectId = project.getId();
        var content = CreatePortfolioRequest.builder().projectId(projectId).portfolioTitle("First")
                .features(List.of(new FeatureDTO("목록", "조회"))).troubleshoots(List.of())
                .overview("Overview").roles("API").techStack(List.of("Java")).status("COMPLETED").draftVersion("").build();
        var first = portfolios.createPortfolio(OWNER, content);
        id = first.getPortfolioId();
        url = "/api/portfolios/" + id + "/share";
        var saved = portfolios.updatePortfolio(OWNER, id, content.toBuilder().portfolioTitle("Published")
                .draftVersion(first.getDraftVersion()).build());
        var entity = em.find(PortfolioEntity.class, id);
        entity.setPublic(true);
        entity.setShareToken(OLD);
        portfolios.saveDraft(OWNER, projectId, content.toBuilder().portfolioTitle("Private")
                .draftVersion(saved.getDraftVersion()).status("DRAFT").build());
        em.flush();
        em.clear();
    }

    private JsonNode change(Map<String, Object> request) throws Exception {
        var result = mvc.perform(post(url).with(user(OWNER)).contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsBytes(request)))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andReturn();
        return mapper.readTree(result.getResponse().getContentAsByteArray()).path("data");
    }

    @Test void preservesLegacyLinksOnReadAndRepeatedShare() throws Exception {
        mvc.perform(get(url).with(user(OWNER))).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.data.isPublic").value(true))
                .andExpect(jsonPath("$.data.shareToken").value(OLD))
                .andExpect(jsonPath("$.data.shareUrl").value("http://localhost:5173/portfolio/share/" + OLD))
                .andExpect(jsonPath("$.data.overview").doesNotExist());
        assertThat(change(Map.of("isPublic", true)).get("shareToken").asText()).isEqualTo(OLD);
        mvc.perform(get(PUBLIC + OLD)).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.data.projectName").value("Published"));
    }

    @Test void rotatesRevokesAndReopensOnlyPublishedContent() throws Exception {
        var original = portfolios.getPortfolio(OWNER, id);
        var draft = portfolios.getProjectPortfolio(OWNER, projectId).getDraft();
        var versions = portfolios.listVersions(OWNER, id).stream().map(v -> v.id()).toList();
        String next = change(Map.of("isPublic", true, "regenerate", true, "expectedShareToken", OLD))
                .path("shareToken").asText();
        assertThat(next).matches("pf_[a-f0-9]{32}").isNotEqualTo(OLD);
        mvc.perform(get(PUBLIC + OLD)).andExpect(status().isNotFound());
        mvc.perform(get(PUBLIC + next)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.projectName").value("Published"));
        var stopped = change(Map.of("isPublic", false, "expectedShareToken", next));
        assertThat(stopped.path("isPublic").asBoolean(true)).isFalse();
        assertThat(stopped.hasNonNull("shareToken") || stopped.hasNonNull("shareUrl")).isFalse();
        mvc.perform(get(PUBLIC + next)).andExpect(status().isNotFound());
        mvc.perform(get(url).with(user(OWNER))).andExpect(jsonPath("$.data.isPublic").value(false));
        var reopened = change(Map.of("isPublic", true, "expectedShareToken", "")).path("shareToken").asText();
        assertThat(reopened).matches("pf_[a-f0-9]{32}").isNotIn(OLD, next);
        mvc.perform(get(PUBLIC + OLD)).andExpect(status().isNotFound());
        mvc.perform(get(PUBLIC + next)).andExpect(status().isNotFound());
        mvc.perform(get(PUBLIC + reopened)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.projectName").value("Published"));
        em.clear();
        var current = portfolios.getProjectPortfolio(OWNER, projectId);
        assertThat(current.getDraft().version()).isEqualTo(draft.version());
        assertThat(current.getDraft().content().getPortfolioTitle()).isEqualTo("Private");
        assertThat(current.getPortfolio().getUpdatedAt()).isEqualTo(original.getUpdatedAt());
        assertThat(portfolios.listVersions(OWNER, id)).extracting(v -> v.id()).containsExactlyElementsOf(versions);
        assertThat(views.report(id, OWNER).total()).isEqualTo(2);
    }

    @Test void staleOrIncompleteCommandsCannotReplaceALink() throws Exception {
        for (var request : List.of("{}", "{\"isPublic\":null}", "{\"isPublic\":true,\"regenerate\":true}",
                "{\"isPublic\":false,\"regenerate\":true}")) {
            mvc.perform(post(url).with(user(OWNER)).contentType(MediaType.APPLICATION_JSON).content(request))
                    .andExpect(status().isBadRequest());
        }
        for (boolean active : List.of(true, false)) {
            mvc.perform(post(url).with(user(OWNER)).contentType(MediaType.APPLICATION_JSON)
                            .content(mapper.writeValueAsBytes(Map.of("isPublic", active, "expectedShareToken", "older"))))
                    .andExpect(status().isConflict());
        }
        assertThat(repository.changeShare(id, true, "older", false, null)).isZero();
        assertThat(portfolios.getShareState(OWNER, id).getShareToken()).isEqualTo(OLD);
    }

    @Test void requiresLoginAndOwnershipEvenForPublicPortfolios() throws Exception {
        mvc.perform(get(url)).andExpect(status().isUnauthorized());
        mvc.perform(get(url).with(user(OTHER))).andExpect(status().isForbidden());
        mvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content("{\"isPublic\":false}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post(url).with(user(OTHER)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"isPublic\":false}")).andExpect(status().isForbidden());
        assertThat(portfolios.getShareState(OWNER, id).getShareToken()).isEqualTo(OLD);
    }

    @Test void aConcurrentContentEditDoesNotReactivateARevokedLink() {
        var stale = em.find(PortfolioEntity.class, id);
        assertThat(stale.isPublic()).isTrue();
        jdbc.update("UPDATE portfolios SET is_public = false, share_token = NULL WHERE id = ?", id);
        stale.setOverview("Later edit");
        em.flush();
        em.clear();
        var actual = em.find(PortfolioEntity.class, id);
        assertThat(actual.isPublic()).isFalse();
        assertThat(actual.getShareToken()).isNull();
        assertThat(actual.getOverview()).isEqualTo("Later edit");
    }
}
