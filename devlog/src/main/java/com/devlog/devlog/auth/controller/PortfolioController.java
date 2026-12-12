package com.devlog.devlog.auth.controller;

import com.devlog.devlog.auth.dto.portfolio.request.AiFeedbackRequest;
import com.devlog.devlog.auth.dto.portfolio.request.CreatePortfolioRequest;
import com.devlog.devlog.auth.dto.portfolio.request.PortfolioPdfRequest;
import com.devlog.devlog.auth.dto.portfolio.request.SharePortfolioRequest;
import com.devlog.devlog.auth.dto.portfolio.response.*;

import com.devlog.devlog.auth.service.PortfolioService;
import com.devlog.devlog.auth.service.PortfolioViews;
import com.devlog.devlog.global.common.ApiResponse;
import com.devlog.devlog.global.common.RateLimitService;
import com.devlog.devlog.global.common.UsageLimitResponse;
import com.devlog.devlog.global.exception.BusinessException;
import com.devlog.devlog.global.exception.ErrorCode;
import com.fasterxml.jackson.core.JsonProcessingException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.util.List;
import org.springframework.http.CacheControl;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class PortfolioController {
        private final PortfolioService portfolioService;
        private final PortfolioViews views;
        private static final String RATE_LIMIT_PREFIX = "portfolio_feedback_limit:";
        private final int MAX_REQUEST_LIMIT = 5;
        private final RateLimitService rateLimitService;

        @PostMapping("/portfolios")
        public ResponseEntity<ApiResponse<PortfolioResponse>> createPortfolio(
                        Authentication authentication,
                        @RequestBody CreatePortfolioRequest request) throws JsonProcessingException {
                PortfolioResponse res = portfolioService.createPortfolio(authentication.getName(), request);
                return ResponseEntity.ok(ApiResponse.success("포트폴리오 저장 성공", res));
        }

        @GetMapping("/portfolios/{portfolioId}")
        public ResponseEntity<ApiResponse<PortfolioDetailResponse>> getPortfolio(
                        Authentication authentication,
                        @PathVariable Long portfolioId) {
                PortfolioDetailResponse res = portfolioService.getPortfolio(authentication.getName(), portfolioId);
                return ResponseEntity.ok(ApiResponse.success("포트폴리오 조회 성공", res));
        }

        @GetMapping("/projects/{projectId}/portfolio")
        public ResponseEntity<ApiResponse<ProjectPortfolioResponse>> getProjectPortfolio(
                        Authentication authentication,
                        @PathVariable Long projectId) {
                ProjectPortfolioResponse res = portfolioService.getProjectPortfolio(authentication.getName(),
                                projectId);
                return ResponseEntity.ok(ApiResponse.success("프로젝트 포트폴리오 조회 성공", res));
        }

        @PutMapping("/projects/{projectId}/portfolio/draft")
        public ResponseEntity<ApiResponse<String>> saveDraft(Authentication authentication,
                        @PathVariable Long projectId, @RequestBody CreatePortfolioRequest request)
                        throws JsonProcessingException {
                String version = portfolioService.saveDraft(authentication.getName(), projectId, request);
                return ResponseEntity.ok(ApiResponse.success("비공개 임시저장 완료", version));
        }

        @PatchMapping("/portfolios/{portfolioID}")
        public ResponseEntity<ApiResponse<PortfolioResponse>> updatePortfolio(
                        Authentication authentication,
                        @PathVariable Long portfolioID,
                        @RequestBody CreatePortfolioRequest request) throws JsonProcessingException {
                PortfolioResponse res = portfolioService.updatePortfolio(authentication.getName(), portfolioID,
                                request);
                return ResponseEntity.ok(ApiResponse.success("포트폴리오 수정 성공", res));
        }

        @DeleteMapping("/portfolios/{portfolioId}")
        public ResponseEntity<ApiResponse<DeletePortfolioResponse>> deletePortfolio(
                        Authentication authentication,
                        @PathVariable Long portfolioId) {
                DeletePortfolioResponse res = portfolioService.deletePortfolio(authentication.getName(), portfolioId);
                return ResponseEntity.ok(ApiResponse.success("포트폴리오 삭제 성공", res));
        }

        @PostMapping("/portfolios/ai-feedback")
        public ResponseEntity<ApiResponse<AiFeedbackResponse>> createAiFeedback(
                        Authentication authentication,
                        @RequestBody AiFeedbackRequest request) {
                String userEmail = authentication.getName();

                UsageLimitResponse usageLimit = rateLimitService.checkAndIncrement(
                                RATE_LIMIT_PREFIX,
                                userEmail,
                                MAX_REQUEST_LIMIT,
                                ErrorCode.AI_FEEDBACK_DAILY_LIMIT_EXCEEDED);

                try {
                        AiFeedbackResponse response = portfolioService.createAiFeedback(userEmail, request);
                        response.setUsageLimit(usageLimit);
                        return ResponseEntity.ok(ApiResponse.success("AI 진단 성공", response));
                } catch (Exception e) {
                        rateLimitService.rollback(RATE_LIMIT_PREFIX, userEmail);
                        throw e;
                }
        }

        @PostMapping(value = "/portfolios/preview", produces = MediaType.APPLICATION_PDF_VALUE)
        public ResponseEntity<byte[]> preview(Authentication authentication, @RequestBody CreatePortfolioRequest request)
                        throws JsonProcessingException {
                return ResponseEntity.ok().cacheControl(org.springframework.http.CacheControl.noStore())
                        .body(portfolioService.preview(authentication.getName(), request));
        }

        @PostMapping(value = "/portfolios/{portfolioId}/pdf", produces = MediaType.APPLICATION_PDF_VALUE)
        public ResponseEntity<byte[]> downloadPdf(
                        Authentication authentication,
                        @PathVariable Long portfolioId,
                        @RequestBody PortfolioPdfRequest request) throws JsonProcessingException {
                PdfDownloadResponse pdf = portfolioService.generatePdf(
                                authentication.getName(),
                                portfolioId,
                                request);
                return ResponseEntity.ok().header(
                                HttpHeaders.CONTENT_DISPOSITION,
                                "attachment; filename=\"" + pdf.getFileName() + "\"")
                                .contentType(MediaType.APPLICATION_PDF).body(pdf.getPdfBytes());
        }

        @GetMapping("/portfolios/{portfolioId}/share")
        public ResponseEntity<ApiResponse<SharePortfolioResponse>> getShareState(
                        Authentication authentication, @PathVariable Long portfolioId) {
                var state = portfolioService.getShareState(authentication.getName(), portfolioId);
                return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                        .body(ApiResponse.success("공유 링크 상태 조회", state));
        }

        @PostMapping("/portfolios/{portfolioId}/share")
        public ResponseEntity<ApiResponse<SharePortfolioResponse>> sharePortfolio(
                        Authentication authentication,
                        @PathVariable Long portfolioId,
                        @RequestBody SharePortfolioRequest request) {
                SharePortfolioResponse res = portfolioService.sharePortfolio(authentication.getName(), portfolioId,
                                request);
                return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                                .body(ApiResponse.success("공유 링크 설정 완료", res));
        }

        @GetMapping("/portfolios/{portfolioId}/versions")
        public ResponseEntity<ApiResponse<List<PortfolioVersion>>> versions(Authentication authentication,
                        @PathVariable Long portfolioId) throws JsonProcessingException {
                var result = portfolioService.listVersions(authentication.getName(), portfolioId);
                return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                        .body(ApiResponse.success("포트폴리오 저장 기록 조회", result));
        }

        public record RestoreVersionRequest(String draftVersion) {}

        @PostMapping("/portfolios/{portfolioId}/versions/{versionId}/restore")
        public ResponseEntity<ApiResponse<PortfolioDraft>> restoreVersion(Authentication authentication,
                        @PathVariable Long portfolioId, @PathVariable String versionId,
                        @RequestBody RestoreVersionRequest request) throws JsonProcessingException {
                var draft = portfolioService.restoreVersion(authentication.getName(), portfolioId, versionId,
                        request.draftVersion());
                return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                        .body(ApiResponse.success("비공개 초안으로 복원했습니다.", draft));
        }

        @GetMapping("/portfolios/{portfolioId}/views")
        public ResponseEntity<ApiResponse<PortfolioViews.Report>> views(Authentication authentication,
                        @PathVariable Long portfolioId) throws JsonProcessingException {
                var report = views.report(portfolioId, authentication.getName());
                return ResponseEntity.ok().cacheControl(org.springframework.http.CacheControl.noStore())
                        .body(ApiResponse.success("공유 포트폴리오 조회 통계", report));
        }

        @GetMapping("/portfolios/share/{shareToken}")
        public ResponseEntity<ApiResponse<SharedPortfolioResponse>> getSharePortfolio(@PathVariable String shareToken) {
                SharedPortfolioResponse res = portfolioService.getSharePortfolio(shareToken);
                try {
                        views.record(res.getId(), shareToken);
                } catch (Exception ignored) {
                        org.slf4j.LoggerFactory.getLogger(PortfolioController.class)
                                .warn("Portfolio view could not be counted");
                }
                return ResponseEntity.ok().cacheControl(org.springframework.http.CacheControl.noStore())
                        .body(ApiResponse.success("공유 포트폴리오 조회 성공", res));
        }

}
