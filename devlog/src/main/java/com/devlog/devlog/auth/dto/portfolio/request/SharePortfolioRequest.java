package com.devlog.devlog.auth.dto.portfolio.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.NoArgsConstructor;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SharePortfolioRequest {
    @JsonProperty("isPublic")
    private Boolean isPublic;
    private boolean regenerate;

    // Empty means the owner saw a private portfolio. Older clients omit this field.
    private String expectedShareToken;
}
