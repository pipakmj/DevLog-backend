package com.devlog.devlog.global.exception;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum ErrorCode {
    // Auth
    USER_NOT_FOUND(HttpStatus.NOT_FOUND, "AUTH-001", "존재하지 않는 사용자입니다."),
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "AUTH-002", "이메일 또는 비밀번호를 확인해 주세요."),
    DUPLICATE_EMAIL(HttpStatus.BAD_REQUEST, "AUTH-003", "이미 존재하는 이메일입니다."),
    INVALID_TOKEN(HttpStatus.UNAUTHORIZED, "AUTH-004", "잘못된 토큰입니다."),
    EXPIRED_TOKEN(HttpStatus.UNAUTHORIZED, "AUTH-005", "만료된 토큰입니다."),
    INVALID_EMAIL(HttpStatus.BAD_REQUEST, "AUTH-008", "유효한 이메일 주소를 입력해 주세요."),
    INVALID_EMAIL_CODE(HttpStatus.BAD_REQUEST, "AUTH-009", "인증 코드가 올바르지 않거나 만료되었습니다."),
    EMAIL_NOT_VERIFIED(HttpStatus.BAD_REQUEST, "AUTH-010", "이메일 인증이 완료되지 않았습니다."),
    EMAIL_COOLDOWN(HttpStatus.TOO_MANY_REQUESTS, "MAIL-001", "인증 메일은 1분에 한 번 요청할 수 있습니다."),
    EMAIL_LIMIT(HttpStatus.TOO_MANY_REQUESTS, "MAIL-002", "인증 메일 발송 한도에 도달했습니다. 나중에 다시 시도해 주세요."),
    EMAIL_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "MAIL-003", "지금은 인증 메일을 발송할 수 없습니다. 잠시 후 다시 시도해 주세요."),

    // Project
    PROJECT_NOT_FOUND(HttpStatus.NOT_FOUND, "PROJECT-001", "프로젝트를 찾을 수 없습니다."),
    UNAUTHORIZED_PROJECT_ACCESS(HttpStatus.FORBIDDEN, "PROJECT-002", "프로젝트에 대한 권한이 없습니다."),
    POST_NOT_FOUND(HttpStatus.NOT_FOUND, "POST-001", "포스트를 찾을 수 없습니다."),
    UNAUTHORIZED_POST_ACCESS(HttpStatus.FORBIDDEN, "POST-002", "포스트에 대한 권한이 없습니다."),
    COMMENT_NOT_FOUND(HttpStatus.NOT_FOUND, "COMMENT-001", "댓글을 찾을 수 없습니다."),
    UNAUTHORIZED_COMMENT_ACCESS(HttpStatus.FORBIDDEN, "COMMENT-002", "댓글에 대한 권한이 없습니다."),
    ANALYSIS_REPOSITORIES(HttpStatus.BAD_REQUEST, "API-002", "중복 없이 공개 저장소를 1~5개 선택해 주세요."),
    REPOSITORY_NOT_PUBLIC(HttpStatus.BAD_REQUEST, "API-003", "분석할 공개 저장소를 확인할 수 없습니다. 주소와 공개 여부를 확인해 주세요."),
    API_RATE_LIMIT_EXCEEDED(HttpStatus.TOO_MANY_REQUESTS, "API-001", "첫 요청부터 5일 동안 분석을 5회까지 요청할 수 있습니다."),
    INVALID_INPUT_VALUE(HttpStatus.BAD_REQUEST, "PROJECT-003", "허용되지 않은 주소입니다."),

    //Portfolio
    INVALID_PORTFOLIO_TITLE(HttpStatus.BAD_REQUEST, "PORTFOLIO-004", "제목은 한 줄로 120자까지 입력해 주세요."),
    DRAFT_CHANGED(HttpStatus.CONFLICT, "PORTFOLIO-005", "다른 창에서 저장했습니다. 작성 내용을 복사한 뒤 새로고침해 주세요."),
    DRAFT_TOO_LARGE(HttpStatus.BAD_REQUEST, "PORTFOLIO-006", "임시저장 용량을 초과했습니다. 글이나 이미지 수를 줄여 주세요."),
    PORTFOLIO_VERSION_NOT_FOUND(HttpStatus.NOT_FOUND, "PORTFOLIO-007", "저장 기록이 변경됐습니다. 목록을 다시 열어 주세요."),
    INVALID_SHARE_REQUEST(HttpStatus.BAD_REQUEST, "PORTFOLIO-008", "공유 링크 설정을 확인해 주세요."),
    SHARE_LINK_CHANGED(HttpStatus.CONFLICT, "PORTFOLIO-009", "공유 상태가 변경됐습니다. 최신 상태를 확인한 뒤 다시 시도해 주세요."),
    PORTFOLIO_NOT_FOUND(HttpStatus.NOT_FOUND, "PORTFOLIO-001", "포트폴리오를 찾을 수 없습니다."),
    UNAUTHORIZED_PORTFOLIO_ACCESS(HttpStatus.FORBIDDEN, "PORTFOLIO-002", "포트폴리오에 대한 권한이 없습니다."),
    AI_FEEDBACK_DAILY_LIMIT_EXCEEDED(HttpStatus.TOO_MANY_REQUESTS,"PORTFOLIO-003","오늘 AI 개선 사용량을 모두 사용했습니다. 내일 다시 시도해 주세요."),

    // Bookmark
    BOOKMARK_NOT_FOUND(HttpStatus.NOT_FOUND, "BOOKMARK-001", "북마크를 찾을 수 없습니다."),
    UNAUTHORIZED_BOOKMARK_ACCESS(HttpStatus.FORBIDDEN, "BOOKMARK-002", "북마크에 대한 권한이 없습니다."),

    // Common
    INTERNAL_SERVER_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "COMMON-001", "서버 내부 오류가 발생했습니다.");

    private final HttpStatus httpStatus;
    private final String code;
    private final String message;
}
