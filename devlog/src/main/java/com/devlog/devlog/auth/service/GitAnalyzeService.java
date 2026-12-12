package com.devlog.devlog.auth.service;

import com.devlog.devlog.auth.dto.github.GitAnalyzeResponse;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

@Service
@RequiredArgsConstructor
public class GitAnalyzeService {
    private final GitHubApiService gitHubApiService;
    private final TechStackExtractor techStackExtractor;
    private final GeminiService geminiService;
    private final ObjectMapper objectMapper;
    private final Executor httpExecutor = Executors.newFixedThreadPool(10);

    // Check even on cache hits in case a previously public repository changed visibility.
    public void checkVisibility(List<String> repositories) {
        repositories.forEach(gitHubApiService::requirePublic);
    }

    private static String limited(String text, int length) {
        if (text == null) return "";
        return text.length() <= length ? text : text.substring(0, length);
    }

    @Cacheable(value = "gitAnalyzeCache", key = "'combined:' + #repositories.toString()")
    public GitAnalyzeResponse analyze(List<String> repositories) {
        Set<String> stack = new LinkedHashSet<>();
        StringBuilder readmes = new StringBuilder();
        List<String> messages = new ArrayList<>();
        int count = 20 / repositories.size();
        for (String name : repositories) {
            var files = CompletableFuture.supplyAsync(() -> gitHubApiService.getRootFiles(name), httpExecutor);
            var readme = CompletableFuture.supplyAsync(() -> gitHubApiService.getReadme(name), httpExecutor);
            var commits = CompletableFuture.supplyAsync(() -> gitHubApiService.getRecentCommits(name, count), httpExecutor);
            stack.addAll(techStackExtractor.extractTechStack(files.join()));
            readmes.append("\n[").append(name).append("]\n")
                    .append(limited(readme.join(), 16000 / repositories.size()));
            commits.join().stream().limit(count).forEach(message ->
                    messages.add("[" + name + "] " + limited(message, 300)));
        }
        String summary = geminiService.summarize(readmes.toString(), messages);
        return buildResponse(new ArrayList<>(stack), summary);
    }

    private GitAnalyzeResponse buildResponse(List<String> techStack, String aiResult) {
        String description = "";
        List<String> features = new ArrayList<>();
        Set<String> finalTechStack = new LinkedHashSet<>(techStack);
        try {
            String cleaned = aiResult
                    .replace("```json", "")
                    .replace("```", "")
                    .trim();
            JsonNode json = objectMapper.readTree(cleaned);
            description = json.get("description").asText();
            if (json.has("techStack")) {
                for (JsonNode tech : json.get("techStack")) {
                    finalTechStack.add(tech.asText());
                }
            }
            for (JsonNode feature : json.get("features")) {
                features.add(feature.asText());
            }
        } catch (Exception e) {
            description = aiResult;
        }
        return GitAnalyzeResponse.builder()
                .techStack(new ArrayList<>(finalTechStack))
                .description(description)
                .features(features)
                .build();
    }
}
