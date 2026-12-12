package com.devlog.devlog.auth.service;

import com.devlog.devlog.auth.dto.github.GitAnalyzeRequest;
import com.devlog.devlog.global.exception.BusinessException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class GitAnalyzeServiceTest {
    private static final String WEB = "https://github.com/demo/web";

    @Test void validatesBeforeQuotaAndRetainsSingleRepoSupport() {
        assertThat(new GitAnalyzeRequest(WEB + ".git", null).repositories()).containsExactly("demo/web");
        for (var inputs : List.of(List.of(WEB, WEB.toUpperCase() + ".git"), List.of("https://other.test/org/web"),
                Collections.nCopies(6, WEB), List.<String>of())) {
            assertThatThrownBy(() -> new GitAnalyzeRequest(null, inputs).repositories())
                    .isInstanceOf(BusinessException.class);
        }
    }

    @Test void combinesEvidenceInOneRequestWithStableTechOrder() {
        var github = mock(GitHubApiService.class);
        var gemini = mock(GeminiService.class);
        var service = new GitAnalyzeService(github, new TechStackExtractor(), gemini, new ObjectMapper());
        when(github.getRootFiles("demo/web")).thenReturn(List.of("package.json"));
        when(github.getRootFiles("demo/api")).thenReturn(List.of("build.gradle"));
        when(github.getReadme(anyString())).thenReturn("docs");
        when(github.getRecentCommits(anyString(), eq(10))).thenReturn(List.of("change"));
        when(gemini.summarize(anyString(), anyList()))
                .thenReturn("{\"description\":\"app\",\"techStack\":[\"Java\",\"React\"],\"features\":[\"posts\"]}");
        var names = new GitAnalyzeRequest(null, List.of(WEB, "https://github.com/demo/api")).repositories();
        service.checkVisibility(names);
        var result = service.analyze(names);
        verify(github).requirePublic("demo/web");
        verify(github).requirePublic("demo/api");
        verify(gemini, only()).summarize("\n[demo/web]\ndocs\n[demo/api]\ndocs",
                List.of("[demo/web] change", "[demo/api] change"));
        assertThat(result.getTechStack()).containsExactly("Node.js", "Java", "Spring Boot", "Gradle", "React");
        assertThat(result.getFeatures()).containsExactly("posts");
    }
}
