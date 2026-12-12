package com.devlog.devlog.global.exception;

import com.devlog.devlog.global.common.ApiResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;
import java.util.stream.Collectors;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

        @ExceptionHandler(MethodArgumentNotValidException.class)
        protected ResponseEntity<ApiResponse<String>> handleMethodArgumentNotValidException(
                        MethodArgumentNotValidException e) {
                String errorMessage = e.getBindingResult().getFieldErrors().stream()
                                .map(error -> error.getDefaultMessage())
                                .collect(Collectors.joining(", "));

                return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                                .body(ApiResponse.error(errorMessage, "VALIDATION-001"));
        }

        @ExceptionHandler(BusinessException.class)
        protected ResponseEntity<ApiResponse<String>> handleBusinessException(BusinessException e) {
                ErrorCode errorCode = e.getErrorCode();
                return ResponseEntity.status(errorCode.getHttpStatus())
                                .body(ApiResponse.error(errorCode.getMessage(), errorCode.getCode()));
        }

        @ExceptionHandler(HttpMessageNotReadableException.class)
        protected ResponseEntity<ApiResponse<String>> invalidBody() {
                return ResponseEntity.badRequest()
                        .body(ApiResponse.error("요청 내용을 확인해 주세요.", "VALIDATION-001"));
        }

        @ExceptionHandler(Exception.class)
        protected ResponseEntity<ApiResponse<String>> handleException(Exception e) {
                // 예외 메시지나 원문 응답에는 인증 정보가 포함될 수 있다.
                StackTraceElement[] trace = e.getStackTrace();
                log.error("Unhandled {} at {}", e.getClass().getSimpleName(),
                        trace.length > 0 ? trace[0] : "unknown");

                return ResponseEntity.status(ErrorCode.INTERNAL_SERVER_ERROR.getHttpStatus())
                                .body(ApiResponse.error(ErrorCode.INTERNAL_SERVER_ERROR.getMessage(),
                                                ErrorCode.INTERNAL_SERVER_ERROR.getCode()));
        }

        @ExceptionHandler(AiFeedbackLimitException.class)
        protected ResponseEntity<ApiResponse<?>> handleAiLimit(
                AiFeedbackLimitException e
        ) {

                return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                        .body(
                                ApiResponse.error(
                                        "오늘 AI 개선 사용량을 모두 사용했습니다. 내일 다시 시도해 주세요.",
                                        Map.of(
                                                "usageLimit",
                                                e.getUsageLimitResponse()
                                        )
                                )
                        );
        }
}
