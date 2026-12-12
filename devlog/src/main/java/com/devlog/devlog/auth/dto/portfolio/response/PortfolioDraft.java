package com.devlog.devlog.auth.dto.portfolio.response;

import com.devlog.devlog.auth.dto.portfolio.request.CreatePortfolioRequest;

public record PortfolioDraft(String version, CreatePortfolioRequest content) {}
