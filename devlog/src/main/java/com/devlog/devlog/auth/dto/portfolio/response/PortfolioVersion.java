package com.devlog.devlog.auth.dto.portfolio.response;

import com.devlog.devlog.auth.dto.portfolio.request.CreatePortfolioRequest;

import java.time.Instant;

public record PortfolioVersion(String id, Kind kind, Instant archivedAt, CreatePortfolioRequest content) {
    public enum Kind { CURRENT, SAVED, BEFORE_RESTORE }
}
