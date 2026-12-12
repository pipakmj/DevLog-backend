package com.devlog.devlog.auth.service;

import com.devlog.devlog.auth.dto.portfolio.request.CreatePortfolioRequest;
import com.devlog.devlog.auth.dto.portfolio.response.PortfolioDetailResponse;
import com.devlog.devlog.auth.dto.portfolio.response.PortfolioVersion;
import com.devlog.devlog.auth.entity.PortfolioHistory;
import com.devlog.devlog.auth.repository.PortfolioHistoryRepository;
import com.devlog.devlog.global.exception.BusinessException;
import com.devlog.devlog.global.exception.ErrorCode;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static com.devlog.devlog.auth.dto.portfolio.response.PortfolioVersion.Kind;

// Called inside the same owner-checked transaction as the corresponding save or restore.
@Component
@RequiredArgsConstructor
class PortfolioVersions {
    private static final int LIMIT = 10;
    private final PortfolioHistoryRepository repository;
    private final ObjectMapper mapper;

    // Only editable fields belong to a revision. Never capture the link, view counts or repository URLs.
    CreatePortfolioRequest editable(PortfolioDetailResponse p) {
        return CreatePortfolioRequest.builder()
                .projectId(p.getProjectId()).portfolioTitle(p.getPortfolioTitle()).templateId(p.getTemplateId())
                .overview(p.getOverview()).roles(p.getRoles()).projectPeriod(p.getProjectPeriod())
                .teamSize(p.getTeamSize()).primaryRole(p.getPrimaryRole()).techStack(p.getTechStack())
                .features(p.getFeatures()).troubleshoots(p.getTroubleshoots()).metrics(p.getMetrics())
                .images(p.getImages()).status("DRAFT").build();
    }

    private PortfolioVersion version(Kind kind, CreatePortfolioRequest content) throws JsonProcessingException {
        // An ID identifies the exact content shown in the preview, never a moving list position.
        String id = UUID.nameUUIDFromBytes(mapper.writeValueAsBytes(content)).toString();
        return new PortfolioVersion(id, kind, kind == Kind.CURRENT ? null : Instant.now(), content);
    }

    private List<PortfolioVersion> read(PortfolioHistory row) throws JsonProcessingException {
        if (row.getVersions() == null) return new ArrayList<>();
        return mapper.readValue(row.getVersions(), new TypeReference<ArrayList<PortfolioVersion>>() {});
    }

    private PortfolioHistory lock(Long id) {
        return repository.findLockedById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.PORTFOLIO_NOT_FOUND));
    }

    private void prepend(PortfolioHistory row, List<PortfolioVersion> history, PortfolioVersion prior)
            throws JsonProcessingException {
        history.removeIf(item -> item.id().equals(prior.id()));
        history.addFirst(prior);
        row.setVersions(mapper.writeValueAsString(history.subList(0, Math.min(LIMIT, history.size()))));
    }

    List<PortfolioVersion> list(PortfolioDetailResponse saved) throws JsonProcessingException {
        var row = repository.findById(saved.getId())
                .orElseThrow(() -> new BusinessException(ErrorCode.PORTFOLIO_NOT_FOUND));
        var items = read(row);
        items.addFirst(version(Kind.CURRENT, editable(saved)));
        return items;
    }

    void onUpdate(CreatePortfolioRequest before, PortfolioDetailResponse updated) throws JsonProcessingException {
        PortfolioVersion previous = version(Kind.SAVED, before);
        String currentId = version(Kind.CURRENT, editable(updated)).id();
        if (previous.id().equals(currentId)) return;
        var row = lock(updated.getId());
        var history = read(row);
        history.removeIf(v -> currentId.equals(v.id()));
        prepend(row, history, previous);
    }

    CreatePortfolioRequest prepareRestore(PortfolioDetailResponse saved, String id, CreatePortfolioRequest draft)
            throws JsonProcessingException {
        var row = lock(saved.getId());
        var history = read(row);
        var current = version(Kind.CURRENT, editable(saved));
        var selected = current.id().equals(id) ? current : history.stream()
                .filter(item -> item.id().equals(id)).findFirst()
                .orElseThrow(() -> new BusinessException(ErrorCode.PORTFOLIO_VERSION_NOT_FOUND));
        if (draft != null) {
            var previous = version(Kind.BEFORE_RESTORE, draft.toBuilder().projectId(saved.getProjectId())
                    .draftVersion(null).status("DRAFT").build());
            if (!previous.id().equals(selected.id()) && !previous.id().equals(current.id())) {
                prepend(row, history, previous);
            }
        }
        return selected.content().toBuilder().projectId(saved.getProjectId()).draftVersion(null).status("DRAFT").build();
    }
}
