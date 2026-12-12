package com.devlog.devlog.auth.service;

import com.devlog.devlog.auth.dto.portfolio.response.PortfolioBuilderProjectResponse;
import com.devlog.devlog.auth.dto.portfolio.response.PortfolioRecordsResponse;
import com.devlog.devlog.auth.entity.UserEntity;
import com.devlog.devlog.auth.repository.PostRepository;
import com.devlog.devlog.auth.repository.ProjectRepository;
import com.devlog.devlog.auth.repository.UserRepository;
import com.devlog.devlog.global.common.CustomPageResponse;
import com.devlog.devlog.global.exception.BusinessException;
import com.devlog.devlog.global.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class PortfolioBuilderService {
    private final UserRepository userRepository;
    private final ProjectRepository projectRepository;
    private final PostRepository postRepository;

    @Transactional(readOnly = true)
    public PortfolioRecordsResponse getRecords(String email, Long projectId) {
        var user = userRepository.findByEmail(email)
                .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));
        var project = projectRepository.findById(projectId)
                .orElseThrow(() -> new BusinessException(ErrorCode.PROJECT_NOT_FOUND));
        if (project.getUserEntity().getId() != user.getId()) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED_PROJECT_ACCESS);
        }

        var rows = postRepository.findPortfolioPosts(projectId, user.getId(), PageRequest.of(0, 20));
        var ids = rows.stream().map(PostRepository.PortfolioPost::getId).toList();
        List<PostRepository.PostTag> tags = ids.isEmpty() ? List.of() : postRepository.findTagsByPostIds(ids);
        var byPost = tags.stream().collect(Collectors.groupingBy(PostRepository.PostTag::getPostId,
                Collectors.mapping(PostRepository.PostTag::getName, Collectors.toList())));
        var posts = rows.stream().map(row -> new PortfolioRecordsResponse.Til(
                row.getId(), row.getTitle(), row.getExcerpt(),
                byPost.getOrDefault(row.getId(), List.of()).stream().sorted().toList())).toList();
        return new PortfolioRecordsResponse(projectId, project.getDescription(), project.getMyRole(),
                project.getGithubUrls(), posts);
    }

    public CustomPageResponse<PortfolioBuilderProjectResponse> getPortfolioBuilderProjects(String userEmail,
            Pageable pageable) {
        UserEntity user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));
        return new CustomPageResponse<>(
                projectRepository.findPageByUserEntityId(user.getId(), pageable)
                        .map(PortfolioBuilderProjectResponse::toResponse));
    }
}
