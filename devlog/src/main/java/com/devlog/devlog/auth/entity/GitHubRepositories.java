package com.devlog.devlog.auth.entity;

import com.devlog.devlog.global.exception.BusinessException;
import com.devlog.devlog.global.exception.ErrorCode;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/** The primary URL stays in github_url for older clients. Only validated URLs can be joined by LF. */
public final class GitHubRepositories {
    private static final Pattern REPOSITORY = Pattern.compile(
            "(?i)^https://github\\.com/([a-z0-9][a-z0-9-]{0,38})/([a-z0-9_.-]{1,104})/?$");

    private GitHubRepositories() {}

    private static String canonical(String url) {
        if (url == null) return null;
        var match = REPOSITORY.matcher(url.strip());
        if (!match.matches()) return null;
        var name = match.group(2).replaceFirst("(?i)\\.git$", "");
        if (name.isEmpty() || name.length() > 100 || name.equals(".") || name.equals("..")) return null;
        return "https://github.com/" + match.group(1) + "/" + name;
    }

    public static List<String> stored(String primary, String extra) {
        List<String> result = new ArrayList<>();
        String first = canonical(primary);
        if (first != null) result.add(first);
        if (extra != null) extra.lines().map(GitHubRepositories::canonical)
                .filter(java.util.Objects::nonNull).forEach(result::add);
        return result;
    }

    public static void apply(ProjectEntity project, String primary, List<String> urls) {
        if (urls == null && primary == null) return;
        if (urls == null) {
            // A legacy edit updates just the primary link, retaining any new links.
            urls = new ArrayList<>();
            if (!primary.isBlank()) urls.add(primary);
            for (String other : stored(null, project.getAdditionalGithubUrls())) {
                if (!other.equalsIgnoreCase(canonical(primary))) urls.add(other);
            }
        }
        Set<String> seen = new HashSet<>();
        List<String> normalized = new ArrayList<>();
        for (String url : urls) {
            String canonical = canonical(url);
            if (canonical == null || !seen.add(canonical.toLowerCase(Locale.ROOT))) {
                throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE);
            }
            normalized.add(canonical);
        }
        String first = normalized.isEmpty() ? null : normalized.removeFirst();
        String extra = normalized.isEmpty() ? null : String.join("\n", normalized);
        if (extra != null && extra.length() > 65535) throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE);
        project.setGithubUrl(first);
        project.setAdditionalGithubUrls(extra);
    }
}
