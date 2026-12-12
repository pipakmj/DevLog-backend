package com.devlog.devlog.auth.controller;

import com.devlog.devlog.auth.entity.PostEntity;
import com.devlog.devlog.auth.entity.ProjectEntity;
import com.devlog.devlog.auth.entity.TagEntity;
import com.devlog.devlog.auth.entity.UserEntity;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class PortfolioRecordsTest {
    @Autowired EntityManager em;
    @Autowired MockMvc mvc;
    private UserEntity owner;
    private UserEntity other;
    private ProjectEntity project;
    private String url;
    private final String email = "author@example.test";

    @BeforeEach void prepare() {
        owner = UserEntity.builder().email(email).nickname("Owner").build();
        other = UserEntity.builder().email("reader@example.test").nickname("Reader").build();
        em.persist(owner);
        em.persist(other);
        project = ProjectEntity.builder().title("Atlas").userEntity(owner).description("Team planner")
                .myRole("Back end").githubUrl("https://github.com/example/server")
                .additionalGithubUrls("https://github.com/example/web").build();
        em.persist(project);
        url = "/api/portfolio-builder/projects/" + project.getId() + "/records";
    }

    private PostEntity write(UserEntity author, ProjectEntity target, int index, TagEntity... tags) {
        var post = PostEntity.builder().user(author).project(target).views(7)
                .title("Post " + index).content("한".repeat(2500))
                .tags(new HashSet<>(List.of(tags)))
                .created_at(LocalDateTime.of(2026, 10, 1, 0, 0).plusMinutes(index)).build();
        em.persist(post);
        return post;
    }

    @Test void onlyOwnLinkedTilAndTagsAreReturnedWithoutTrackingAView() throws Exception {
        var tag = TagEntity.builder().name("Spring").build();
        em.persist(tag);
        var own = write(owner, project, 1, tag);
        var second = ProjectEntity.builder().title("Atlas").userEntity(owner).build();
        em.persist(second);
        write(owner, second, 2);
        write(owner, null, 3);
        write(other, project, 4);
        em.flush();
        em.clear();
        mvc.perform(get(url).with(user(email))).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.data.description").value("Team planner"))
                .andExpect(jsonPath("$.data.myRole").value("Back end"))
                .andExpect(jsonPath("$.data.githubUrls.length()").value(2))
                .andExpect(jsonPath("$.data.posts.length()").value(1))
                .andExpect(jsonPath("$.data.posts[0].title").value("Post 1"))
                .andExpect(jsonPath("$.data.posts[0].tags[0]").value("Spring"))
                .andExpect(jsonPath("$.data.posts[0].excerpt").value("한".repeat(2000)))
                .andExpect(jsonPath("$.data.posts[0].user").doesNotExist());
        em.clear();
        assertThat(em.find(PostEntity.class, own.getId()).getViews()).isEqualTo(7);
    }

    @Test void returnsNewestTwentyEvenWhenIdsAreInReverseChronologicalOrder() throws Exception {
        for (int i = 21; i > 0; i--) write(owner, project, i);
        mvc.perform(get(url).with(user(email))).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.posts.length()").value(20))
                .andExpect(jsonPath("$.data.posts[0].title").value("Post 21"))
                .andExpect(jsonPath("$.data.posts[19].title").value("Post 2"));
    }

    @Test void emptyProjectHasNoUnrelatedPosts() throws Exception {
        mvc.perform(get(url).with(user(email))).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.posts").isEmpty());
    }

    @Test void requiresLoginAndProjectOwnership() throws Exception {
        mvc.perform(get(url)).andExpect(status().isUnauthorized());
        mvc.perform(get(url).with(user(other.getEmail()))).andExpect(status().isForbidden());
    }
}
