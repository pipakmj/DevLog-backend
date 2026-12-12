package com.devlog.devlog.auth.dto.portfolio.response;

import java.util.List;

public record PortfolioRecordsResponse(Long projectId, String description, String myRole,
                                       List<String> githubUrls, List<Til> posts) {
    public record Til(Long id, String title, String excerpt, List<String> tags) {}
}
