package com.devlog.devlog.auth.controller;

import com.devlog.devlog.auth.dto.post.*;
import com.devlog.devlog.auth.service.PostService;
import com.devlog.devlog.global.common.ApiResponse;
import com.devlog.devlog.global.common.CustomPageResponse;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/posts")
@RequiredArgsConstructor
public class PostController {
    private final PostService postService;

    @PostMapping
    public ResponseEntity<ApiResponse<Void>> createPost(Authentication authentication,
            @RequestBody PostRequest postRequest) {
        String userEmail = authentication.getName();
        postService.createPost(userEmail, postRequest);
        return ResponseEntity.ok(ApiResponse.success("포스트가 성공적으로 저장되었습니다."));
    }

    @PatchMapping("/edit/{postId}")
    public ResponseEntity<ApiResponse<Void>> updatePost(
            Authentication authentication,
            @PathVariable Long postId ,
            @RequestBody PostRequest postRequest) {
        String userEmail = authentication.getName();
        postService.updatePost(userEmail, postId, postRequest);
        return ResponseEntity.ok(ApiResponse.success("포스트 업데이트가 성공적으로 완료되었습니다. "));
    }

    @Operation(summary = "TIL 목록 조회",
            description = "페이지 번호, 크기, 정렬에 따라 TIL과 태그를 반환합니다. 프로젝트 연결이 없는 글도 포함합니다.")
    @GetMapping
    public ResponseEntity<ApiResponse<CustomPageResponse<PostResponse>>> getAllPosts(@PageableDefault(size = 10, sort = "id", direction = Sort.Direction.DESC) Pageable pageable) {
        CustomPageResponse<PostResponse> postResponseList = postService.getAllPosts(pageable);
        return ResponseEntity.ok(ApiResponse.success("포스트 목록 조회가 성공적으로 완료되었습니다.", postResponseList));
    }

    @GetMapping("/{postId}")
    public ResponseEntity<ApiResponse<PostDetailResponse>> getDetailPost(@PathVariable Long postId) {
        return ResponseEntity.ok(ApiResponse.success("상세 포스트 조회가 성공적으로 완료되었습니다.", postService.getDetailPost(postId)));
    }

    @Operation(summary = "조회수 갱신", description = "새로 집계한 경우 현재 조회수를 반환하고, 중복 조회는 data가 null입니다.")
    @PatchMapping("/{postId}/views")
    public ResponseEntity<ApiResponse<Integer>> updatePostViewCount(@PathVariable Long postId, HttpServletRequest request) {
        String clientIp = request.getRemoteAddr();
        Integer views = postService.updatePostViewCount(postId, clientIp);
        return ResponseEntity.ok(ApiResponse.success("조회수 업데이트가 성공적으로 완료되었습니다.", views));
    }

    @DeleteMapping("/{postId}")
    public ResponseEntity<ApiResponse<Void>> deletePost(Authentication authentication, @PathVariable Long postId) {
        String userEmail = authentication.getName();
        postService.deletePost(userEmail, postId);
        return ResponseEntity.ok(ApiResponse.success("포스트가 성공적으로 삭제되었습니다"));
    }

    @PostMapping("/{postId}/like")
    public ResponseEntity<ApiResponse<LikesResponse>> likePost(Authentication authentication, @PathVariable Long postId) {
        String userEmail = authentication.getName();
        return ResponseEntity.ok(ApiResponse.success("좋아요가 성공적으로 업데이트 되었습니다.", postService.likePost(userEmail, postId)));
    }

    @GetMapping("/{postId}/like/status")
    public ResponseEntity<ApiResponse<LikesResponse>> likePostStatus(Authentication authentication, @PathVariable Long postId) {
        String userEmail = (authentication != null) ? authentication.getName() : null;
        return ResponseEntity.ok(ApiResponse.success("좋아요 수 조회가 성공적으로 완료되었습니다", postService.likePostStatus(userEmail, postId)));
    }

    @PostMapping("/{postId}/comments")
    public ResponseEntity<ApiResponse<Void>> createPostComment(Authentication authentication, @PathVariable Long postId, @RequestBody CommentRequest commentRequest) {
        String userEmail = authentication.getName();
        postService.createPostComment(userEmail, postId, commentRequest);
        return ResponseEntity.ok(ApiResponse.success("댓글 작성이 성공적으로 완료되었습니다."));
    }

    @GetMapping("/{postId}/comments")
    public ResponseEntity<ApiResponse<List<CommentResponse>>> getPostComments(@PathVariable Long postId) {
        return ResponseEntity.ok(ApiResponse.success("댓글 조회가 성공적으로 완료되었습니다.", postService.getPostComments(postId)));
    }

    @DeleteMapping("/{commentId}/comments")
    public ResponseEntity<ApiResponse<Void>> deletePostComment(Authentication authentication, @PathVariable Long commentId) {
        String userEmail = authentication.getName();
        postService.deletePostComment(userEmail, commentId);
        return ResponseEntity.ok(ApiResponse.success("댓글 작성이 성공적으로 삭제되었습니다."));
    }

    @PatchMapping("/{commentId}/comments")
    public ResponseEntity<ApiResponse<Void>> updatePostComment(
            Authentication authentication,
            @PathVariable Long commentId,
            @RequestBody CommentRequest commentRequest
    ) {
        String userEmail = authentication.getName();
        postService.updatePostComment(userEmail, commentId, commentRequest);
        return ResponseEntity.ok(ApiResponse.success("댓글 수정이 성공적으로 완료되었습니다."));
    }
}
