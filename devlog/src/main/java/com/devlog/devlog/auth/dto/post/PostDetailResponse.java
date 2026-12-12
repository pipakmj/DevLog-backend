package com.devlog.devlog.auth.dto.post;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PostDetailResponse {
    private Long id;
    private String title;
    private String content;
    private String author;
    private LocalDateTime date;
    private List<String> tags;
    private String projectName;
    private Long projectId;
    private int views;

    public PostDetailResponse(Long id, String title, String content, String author, LocalDateTime date,
                              String projectName, Long projectId, int views) {
        this(id, title, content, author, date, new ArrayList<>(), projectName, projectId, views);
    }
}
