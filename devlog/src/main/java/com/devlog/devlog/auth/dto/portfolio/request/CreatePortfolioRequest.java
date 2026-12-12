package com.devlog.devlog.auth.dto.portfolio.request;

import com.devlog.devlog.auth.entity.PortfolioTemplate;

import com.devlog.devlog.auth.dto.portfolio.FeatureDTO;
import com.devlog.devlog.auth.dto.portfolio.PortfolioImageDTO;
import com.devlog.devlog.auth.dto.portfolio.TroubleshootDTO;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.List;

@Getter
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class CreatePortfolioRequest {
    private Long projectId;
    private String portfolioTitle;
    private String draftVersion;
    private PortfolioTemplate templateId;
    private String overview;
    private String roles;
    private String projectPeriod;
    private String teamSize;
    private String primaryRole;
    private List<String> techStack;
    private List<FeatureDTO> features;
    private List<TroubleshootDTO> troubleshoots;
    private String metrics;
    private PortfolioImageDTO images;
    private String status;
}
