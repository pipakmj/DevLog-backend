package com.devlog.devlog.auth.dto.github;

import com.devlog.devlog.auth.entity.GitHubRepositories;
import com.devlog.devlog.global.exception.BusinessException;
import com.devlog.devlog.global.exception.ErrorCode;
import java.util.ArrayList;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor
@AllArgsConstructor
public class GitAnalyzeRequest {
    private String gitUrl;
    private List<String> gitUrls;

    public List<String> repositories() {
        if (gitUrls != null && gitUrl != null) throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE);
        List<String> input = gitUrls == null ? java.util.Collections.singletonList(gitUrl) : gitUrls;
        if (input.isEmpty() || input.size() > 5) throw new BusinessException(ErrorCode.ANALYSIS_REPOSITORIES);
        List<String> names = new ArrayList<>();
        for (String url : input) {
            String canonical = GitHubRepositories.canonical(url);
            if (canonical == null) throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE);
            String name = canonical.substring("https://github.com/".length());
            if (names.stream().anyMatch(name::equalsIgnoreCase)) {
                throw new BusinessException(ErrorCode.ANALYSIS_REPOSITORIES);
            }
            names.add(name);
        }
        return List.copyOf(names);
    }
}
