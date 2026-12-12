package com.devlog.devlog.auth.service;

import com.devlog.devlog.auth.dto.portfolio.FeatureDTO;
import com.devlog.devlog.auth.dto.portfolio.ImageDTO;
import com.devlog.devlog.auth.dto.portfolio.PortfolioImageDTO;
import com.devlog.devlog.auth.dto.portfolio.TroubleshootDTO;
import com.devlog.devlog.auth.dto.portfolio.request.*;
import com.devlog.devlog.auth.dto.portfolio.response.*;
import com.devlog.devlog.auth.entity.PortfolioEntity;
import com.devlog.devlog.auth.entity.PortfolioTemplate;
import com.devlog.devlog.auth.entity.ProjectEntity;
import com.devlog.devlog.auth.entity.UserEntity;
import com.devlog.devlog.auth.repository.PortfolioRepository;
import com.devlog.devlog.auth.repository.ProjectRepository;
import com.devlog.devlog.auth.repository.UserRepository;
import com.devlog.devlog.global.common.PdfGenerator;
import com.devlog.devlog.global.exception.BusinessException;
import com.devlog.devlog.global.exception.ErrorCode;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
@RequiredArgsConstructor
public class PortfolioService {
    @Value("${FRONTEND_URL}")
    private String frontendBaseUrl;
    private final UserRepository userRepository;
    private final ProjectRepository projectRepository;
    private final PortfolioRepository portfolioRepository;
    private final ObjectMapper objectMapper;
    private final PdfGenerator pdfGenerator;
    private final GeminiService geminiService;
    private final PortfolioVersions versions;

    private String title(String value) {
        if (value == null || value.isBlank()) return null;
        String result = value.strip();
        if (result.length() > 120 || result.chars().anyMatch(Character::isISOControl)) {
            throw new BusinessException(ErrorCode.INVALID_PORTFOLIO_TITLE);
        }
        return result;
    }

    private PortfolioDraft readDraft(String json) {
        if (json == null) return null;
        try {
            return objectMapper.readValue(json, PortfolioDraft.class);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot read portfolio draft", e);
        }
    }

    private PortfolioDraft lockDraft(Long id, String expected) {
        PortfolioDraft current = readDraft(projectRepository.lockDraft(id).orElse(null));
        if (!Objects.equals(current == null ? "" : current.version(), expected)) {
            throw new BusinessException(ErrorCode.DRAFT_CHANGED);
        }
        return current;
    }

    // Keep a version even after publishing, so an older tab cannot recreate a stale draft.
    private String replaceDraft(Long id, String expected, CreatePortfolioRequest content)
            throws JsonProcessingException {
        lockDraft(id, expected);
        return writeDraft(id, content);
    }

    private String writeDraft(Long id, CreatePortfolioRequest content) throws JsonProcessingException {
        String version = UUID.randomUUID().toString();
        String json = objectMapper.writeValueAsString(new PortfolioDraft(version, content));
        if (json.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 65535) {
            throw new BusinessException(ErrorCode.DRAFT_TOO_LARGE);
        }
        if (projectRepository.writeDraft(id, json) != 1) throw new BusinessException(ErrorCode.PROJECT_NOT_FOUND);
        return version;
    }

    @Transactional
    public String saveDraft(String email, Long projectId, CreatePortfolioRequest request)
            throws JsonProcessingException {
        ProjectEntity project = projectRepository.findById(projectId)
                .orElseThrow(() -> new BusinessException(ErrorCode.PROJECT_NOT_FOUND));
        if (!Objects.equals(project.getUserEntity().getEmail(), email)) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED_PROJECT_ACCESS);
        }
        title(request.getPortfolioTitle());
        return replaceDraft(projectId, request.getDraftVersion(), request);
    }

    @Transactional(rollbackFor = JsonProcessingException.class)
    public PortfolioResponse createPortfolio(
            String userEmail,
            CreatePortfolioRequest request
    ) throws JsonProcessingException {

        UserEntity user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));

        ProjectEntity project = projectRepository.findById(request.getProjectId())
                .orElseThrow(() -> new BusinessException(ErrorCode.PROJECT_NOT_FOUND));

        if(!project.getUserEntity().equals(user)) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED_PROJECT_ACCESS);
        }
        if (Objects.equals(request.getStatus(), "COMPLETED")) {
            validateCompleted(request);
        }
        String version = request.getDraftVersion() == null ? null
                : replaceDraft(project.getId(), request.getDraftVersion(), null);
        PortfolioEntity portfolio = portfolioRepository.save(buildPortfolio(project, request));

        return PortfolioResponse.builder()
                .draftVersion(version)
                .portfolioId(portfolio.getId())
                .status(portfolio.getStatus())
                .updatedAt(portfolio.getUpdatedAt())
                .build();
    }

    @Transactional(readOnly = true)
    public byte[] preview(String email, CreatePortfolioRequest request) throws JsonProcessingException {
        ProjectEntity project = projectRepository.findById(request.getProjectId())
                .orElseThrow(() -> new BusinessException(ErrorCode.PROJECT_NOT_FOUND));
        if (!Objects.equals(project.getUserEntity().getEmail(), email)) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED_PROJECT_ACCESS);
        }
        PortfolioEntity preview = buildPortfolio(project, request);
        preview.setUpdatedAt(java.time.LocalDateTime.now(java.time.ZoneId.of("Asia/Seoul")));
        return pdfGenerator.generatePdf(preview);
    }

    private PortfolioEntity buildPortfolio(ProjectEntity project, CreatePortfolioRequest request)
            throws JsonProcessingException {
        return PortfolioEntity.builder()
                .portfolioTitle(title(request.getPortfolioTitle()))
                .templateId(Objects.requireNonNullElse(request.getTemplateId(), PortfolioTemplate.BASIC))
                .overview(request.getOverview())
                .roles(request.getRoles())
                .projectPeriod(request.getProjectPeriod())
                .teamSize(request.getTeamSize())
                .primaryRole(request.getPrimaryRole())
                .techStackJson(
                        objectMapper.writeValueAsString(
                                request.getTechStack()
                        )
                )
                .featuresJson(
                        objectMapper.writeValueAsString(
                                request.getFeatures()
                        )
                )
                .troubleshootsJson(
                        objectMapper.writeValueAsString(
                                request.getTroubleshoots()
                        )
                )
                .imagesJson(
                        objectMapper.writeValueAsString(
                                request.getImages()
                        )
                )
                .metrics(request.getMetrics())
                .status(request.getStatus())
                .project(project)
                .build();
    }
    @Transactional(readOnly = true)
    public PortfolioDetailResponse getPortfolio(String userEmail, Long portfolioId) {
        UserEntity user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));
        PortfolioEntity portfolioEntity = portfolioRepository.findById(portfolioId)
                .orElseThrow(() -> new BusinessException(ErrorCode.PORTFOLIO_NOT_FOUND));
        if(!portfolioEntity.getProject().getUserEntity().equals(user)) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED_PORTFOLIO_ACCESS);
        }
        return convertToResponse(portfolioEntity);
    }

    @Transactional(readOnly = true)
    public List<PortfolioVersion> listVersions(String email, Long portfolioId) throws JsonProcessingException {
        return versions.list(getPortfolio(email, portfolioId));
    }

    @Transactional(rollbackFor = JsonProcessingException.class)
    public PortfolioDraft restoreVersion(String email, Long portfolioId, String versionId, String draftVersion)
            throws JsonProcessingException {
        var saved = getPortfolio(email, portfolioId);
        var current = lockDraft(saved.getProjectId(), draftVersion);
        var selected = versions.prepareRestore(saved, versionId, current == null ? null : current.content());
        String next = writeDraft(saved.getProjectId(), selected);
        return new PortfolioDraft(next, selected);
    }

    @Transactional(readOnly = true)
    public ProjectPortfolioResponse getProjectPortfolio(String userEmail, Long projectId) {
        UserEntity user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));
        ProjectEntity project = projectRepository.findById(projectId)
                .orElseThrow(() -> new BusinessException(ErrorCode.PROJECT_NOT_FOUND));
        if(!project.getUserEntity().equals(user)) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED_PROJECT_ACCESS);
        }
        Optional<PortfolioEntity> portfolioEntityOptional = portfolioRepository.findByProjectId(projectId);
        return ProjectPortfolioResponse.builder()
                .draft(readDraft(project.getPortfolioDraft()))
                .exists(portfolioEntityOptional.isPresent())
                .portfolio(portfolioEntityOptional.map(this::convertToResponse).orElseGet(() -> createInitialPortfolio(project)))
                .build();
    }
    @Transactional(rollbackFor = JsonProcessingException.class)
    public PortfolioResponse updatePortfolio(
            String userEmail,
            Long portfolioId,
            CreatePortfolioRequest request) throws JsonProcessingException {
        UserEntity user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));
        PortfolioEntity portfolioEntity = portfolioRepository.findById(portfolioId)
                .orElseThrow(() -> new BusinessException(ErrorCode.PORTFOLIO_NOT_FOUND));
        if(!portfolioEntity.getProject().getUserEntity().equals(user)) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED_PORTFOLIO_ACCESS);
        }
        if("COMPLETED".equals(request.getStatus())) {
            validateCompleted(request);
        }
        String version = request.getDraftVersion() == null ? null
                : replaceDraft(portfolioEntity.getProject().getId(), request.getDraftVersion(), null);
        var previous = versions.editable(convertToResponse(portfolioEntity));
        // Older clients omit templateId. Preserve the published choice on these edits.
        if (request.getTemplateId() != null) {
            portfolioEntity.setTemplateId(request.getTemplateId());
        }
        if (request.getPortfolioTitle() != null) {
            portfolioEntity.setPortfolioTitle(title(request.getPortfolioTitle()));
        }
        portfolioEntity.setOverview(
                request.getOverview()
        );
        portfolioEntity.setRoles(
                request.getRoles()
        );
        portfolioEntity.setMetrics(
                request.getMetrics()
        );
        portfolioEntity.setProjectPeriod(
                request.getProjectPeriod()
        );
        portfolioEntity.setTeamSize(
                request.getTeamSize()
        );
        portfolioEntity.setPrimaryRole(
                request.getPrimaryRole()
        );
        portfolioEntity.setStatus(
                request.getStatus()
        );
        portfolioEntity.setTechStackJson(
                objectMapper.writeValueAsString(
                        request.getTechStack()
                )
        );
        portfolioEntity.setFeaturesJson(
                objectMapper.writeValueAsString(
                        request.getFeatures()
                )
        );
        portfolioEntity.setTroubleshootsJson(
                objectMapper.writeValueAsString(
                        request.getTroubleshoots()
                )
        );
        portfolioEntity.setImagesJson(
                objectMapper.writeValueAsString(
                        request.getImages()
                )
        );

        versions.onUpdate(previous, convertToResponse(portfolioEntity));
        portfolioRepository.save(portfolioEntity);
        return PortfolioResponse.builder()
                .draftVersion(version)
                .portfolioId(portfolioEntity.getId())
                .status(portfolioEntity.getStatus())
                .updatedAt(portfolioEntity.getUpdatedAt())
                .build();
    }
    @Transactional
    public DeletePortfolioResponse deletePortfolio(String userEmail, Long portfolioId) {
        UserEntity user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));

        PortfolioEntity portfolioEntity = portfolioRepository.findById(portfolioId)
                .orElseThrow(() -> new BusinessException(ErrorCode.PORTFOLIO_NOT_FOUND));

        if(portfolioEntity.getProject().getUserEntity().getId() != user.getId()) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED_PORTFOLIO_ACCESS);
        }
        ProjectEntity project = portfolioEntity.getProject();
        /*
         * 양방향 OneToOne 관계 해제
         *
         * ProjectEntity -> PortfolioEntity 참조가 남아있는 상태에서
         * PortfolioEntity를 삭제하면 Hibernate flush 과정에서
         * TransientObjectException이 발생할 수 있음.
         *
         * 추후 구조 개선 시:
         * 1. Portfolio를 독립 엔티티로 관리하거나
         * 2. orphanRemoval/cascade 정책 재검토 필요
         */
        projectRepository.writeDraft(project.getId(), null);
        project.setPortfolioEntity(null);
        // 변경된 연관관계 반영
        projectRepository.save(project);
        /*
         * 포트폴리오 삭제
         *
         * 현재 OneToOne 양방향 관계로 인해
         * 관계 해제 후 삭제를 수행한다.
         */
        portfolioRepository.delete(portfolioEntity);
        return DeletePortfolioResponse.builder()
                .portfolioId(portfolioId)
                .build();
    }

    public AiFeedbackResponse createAiFeedback(String userEmail, AiFeedbackRequest request){
        UserEntity user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));
        ProjectEntity project = projectRepository.findById(request.getProjectId())
                .orElseThrow(() -> new BusinessException(ErrorCode.PROJECT_NOT_FOUND));

        if(!project.getUserEntity().equals(user)) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED_PROJECT_ACCESS);
        }
        return geminiService.PortfolioAiFeedback(request);
    }

    public PdfDownloadResponse generatePdf(
            String userEmail,
            Long portfolioId,
            PortfolioPdfRequest request
    ) throws JsonProcessingException {
        UserEntity user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));

        PortfolioEntity portfolioEntity = portfolioRepository.findById(portfolioId)
                .orElseThrow(() -> new BusinessException(ErrorCode.PORTFOLIO_NOT_FOUND));

        if(portfolioEntity.getProject().getUserEntity().getId() != user.getId()) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED_PORTFOLIO_ACCESS);
        }
        byte[] pdfBytes = pdfGenerator.generatePdf(portfolioEntity);

        return PdfDownloadResponse.builder()
                .fileName(request.getFileName())
                .pdfBytes(pdfBytes)
                .build();
    }

    private PortfolioEntity ownedPortfolio(String email, Long portfolioId) {
        var portfolio = portfolioRepository.findById(portfolioId)
                .orElseThrow(() -> new BusinessException(ErrorCode.PORTFOLIO_NOT_FOUND));
        if (!Objects.equals(portfolio.getProject().getUserEntity().getEmail(), email)) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED_PORTFOLIO_ACCESS);
        }
        return portfolio;
    }

    private String activeToken(PortfolioEntity portfolio) {
        String token = portfolio.getShareToken();
        return portfolio.isPublic() && token != null && !token.isBlank() ? token : null;
    }

    private SharePortfolioResponse shareState(Long id, String token) {
        String url = token == null ? null : frontendBaseUrl.replaceAll("/+$", "") + "/portfolio/share/" + token;
        return SharePortfolioResponse.builder().portfolioId(id).isPublic(token != null)
                .shareToken(token).shareUrl(url).build();
    }

    @Transactional(readOnly = true)
    public SharePortfolioResponse getShareState(String email, Long portfolioId) {
        return shareState(portfolioId, activeToken(ownedPortfolio(email, portfolioId)));
    }

    @Transactional
    public SharePortfolioResponse sharePortfolio(String email, Long portfolioId, SharePortfolioRequest request) {
        var portfolio = ownedPortfolio(email, portfolioId);
        String current = activeToken(portfolio);
        String expected = request.getExpectedShareToken();
        if (request.getIsPublic() == null ||
                (request.isRegenerate() && (!request.getIsPublic() || expected == null || expected.isBlank()))) {
            throw new BusinessException(ErrorCode.INVALID_SHARE_REQUEST);
        }
        if (expected != null && !expected.equals(Objects.toString(current, ""))) {
            throw new BusinessException(ErrorCode.SHARE_LINK_CHANGED);
        }

        boolean active = request.getIsPublic();
        String next = active ? current : null;
        if (active && (next == null || request.isRegenerate())) {
            next = "pf_" + UUID.randomUUID().toString().replace("-", "");
        }
        if (active != portfolio.isPublic() || !Objects.equals(next, portfolio.getShareToken())) {
            int changed = portfolioRepository.changeShare(
                    portfolioId, portfolio.isPublic(), portfolio.getShareToken(), active, next);
            if (changed != 1) throw new BusinessException(ErrorCode.SHARE_LINK_CHANGED);
        }
        return shareState(portfolioId, next);
    }

    @Transactional(readOnly = true)
    public SharedPortfolioResponse getSharePortfolio(String shareToken) {
        PortfolioEntity portfolioEntity = portfolioRepository.findByShareToken(shareToken)
                .filter(portfolio -> shareToken.equals(activeToken(portfolio)))
                .orElseThrow(() -> new BusinessException(ErrorCode.PORTFOLIO_NOT_FOUND));
        try {
            List<String> techStack =
                    objectMapper.readValue(
                            portfolioEntity.getTechStackJson(),
                            new TypeReference<List<String>>() {}
                    );
            List<FeatureDTO> features =
                    objectMapper.readValue(
                            portfolioEntity.getFeaturesJson(),
                            new TypeReference<List<FeatureDTO>>() {}
                    );
            List<TroubleshootDTO> troubleshoots =
                    objectMapper.readValue(
                            portfolioEntity.getTroubleshootsJson(),
                            new TypeReference<List<TroubleshootDTO>>() {}
                    );
            PortfolioImageDTO images =
                    objectMapper.readValue(
                            portfolioEntity.getImagesJson(),
                            PortfolioImageDTO.class
                    );
            return SharedPortfolioResponse.builder()
                    .id(portfolioEntity.getId())
                    .projectName(portfolioEntity.displayTitle())
                    .templateId(portfolioEntity.getTemplateId())
                    .githubUrls(portfolioEntity.getProject().getGithubUrls())
                    .projectPeriod(portfolioEntity.getProjectPeriod())
                    .teamSize(portfolioEntity.getTeamSize())
                    .primaryRole(portfolioEntity.getPrimaryRole())
                    .overview(portfolioEntity.getOverview())
                    .roles(portfolioEntity.getRoles())
                    .techStack(techStack)
                    .features(features)
                    .troubleshoots(troubleshoots)
                    .metrics(portfolioEntity.getMetrics())
                    .images(images)
                    .updatedAt(portfolioEntity.getUpdatedAt())
                    .build();
        } catch (JsonProcessingException e) {
            throw new RuntimeException(e);
        }
    }

    private void validateCompleted(
            CreatePortfolioRequest request
    ) {
        if (request.getOverview() == null ||
                request.getOverview().isBlank()) {
            throw new IllegalArgumentException(
                    "overview는 필수입니다."
            );
        }
        if (request.getRoles() == null ||
                request.getRoles().isBlank()) {
            throw new IllegalArgumentException(
                    "roles는 필수입니다."
            );
        }
        if (request.getTechStack() == null ||
                request.getTechStack().isEmpty()) {
            throw new IllegalArgumentException(
                    "techStack은 필수입니다."
            );
        }
        if (request.getFeatures() == null ||
                request.getFeatures().isEmpty()) {
            throw new IllegalArgumentException(
                    "features는 필수입니다."
            );
        }
    }

    private PortfolioDetailResponse convertToResponse(
            PortfolioEntity portfolio
    ) {
        try {
            List<String> techStack =
                    objectMapper.readValue(
                            portfolio.getTechStackJson(),
                            new TypeReference<List<String>>() {}
                    );
            List<FeatureDTO> features =
                    objectMapper.readValue(
                            portfolio.getFeaturesJson(),
                            new TypeReference<List<FeatureDTO>>() {}
                    );
            List<TroubleshootDTO> troubleshoots =
                    objectMapper.readValue(
                            portfolio.getTroubleshootsJson(),
                            new TypeReference<List<TroubleshootDTO>>() {}
                    );
            PortfolioImageDTO images =
                    objectMapper.readValue(
                            portfolio.getImagesJson(),
                            PortfolioImageDTO.class
                    );
            return PortfolioDetailResponse.builder()
                    .id(portfolio.getId())
                    .projectId(portfolio.getProject().getId())
                    .projectName(portfolio.displayTitle())
                    .templateId(portfolio.getTemplateId())
                    .portfolioTitle(portfolio.getPortfolioTitle())
                    .githubUrls(portfolio.getProject().getGithubUrls())
                    .overview(portfolio.getOverview())
                    .roles(portfolio.getRoles())
                    .projectPeriod(portfolio.getProjectPeriod())
                    .teamSize(portfolio.getTeamSize())
                    .primaryRole(portfolio.getPrimaryRole())
                    .techStack(techStack)
                    .features(features)
                    .troubleshoots(troubleshoots)
                    .metrics(portfolio.getMetrics())
                    .images(images)
                    .status(portfolio.getStatus())
                    .isPublic(portfolio.isPublic())
                    .shareToken(portfolio.getShareToken())
                    .createdAt(portfolio.getCreatedAt())
                    .updatedAt(portfolio.getUpdatedAt())
                    .build();
        } catch (JsonProcessingException e) {
            throw new RuntimeException(e);
        }
    }

    private PortfolioDetailResponse createInitialPortfolio(ProjectEntity project) {
        return PortfolioDetailResponse.builder()
                .id(null)
                .projectId(project.getId())
                .projectName(project.getTitle())
                .templateId(PortfolioTemplate.BASIC)
                .githubUrls(project.getGithubUrls())
                .overview("")
                .roles("")
                .projectPeriod("")
                .teamSize("")
                .primaryRole("")
                .techStack(Arrays.stream(
                        Objects.toString(project.getTechStack(), "").split(",")
                ).map(String::trim).toList()
                )
                .features(List.of())
                .troubleshoots(List.of())
                .metrics("")
                .images(PortfolioImageDTO.builder()
                        .architecture(new ImageDTO(null, ""))
                        .erd(new ImageDTO(null, ""))
                        .ui(List.of())
                        .build()
                )
                .status("DRAFT")
                .isPublic(false)
                .shareToken(null)
                .build();
    }
}
