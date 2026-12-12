package com.devlog.devlog.auth.entity;

import com.fasterxml.jackson.annotation.JsonCreator;

public enum PortfolioTemplate {
    BASIC, CAREER, TECHNICAL;

    // Accept stable names only. Never interpret numbers as enum positions.
    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public static PortfolioTemplate fromId(String id) {
        return valueOf(id);
    }
}
