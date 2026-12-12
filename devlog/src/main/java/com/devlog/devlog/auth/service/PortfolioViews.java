package com.devlog.devlog.auth.service;

import com.devlog.devlog.auth.repository.PortfolioRepository;
import com.devlog.devlog.global.exception.BusinessException;
import com.devlog.devlog.global.exception.ErrorCode;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

@Service
@RequiredArgsConstructor
public class PortfolioViews {
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    private final PortfolioRepository portfolios;

    record Counts(long total, Map<String, Long> days) {
        Counts add(LocalDate today) {
            var next = new TreeMap<>(days);
            next.headMap(today.minusDays(29).toString()).clear();
            next.merge(today.toString(), 1L, Long::sum);
            return new Counts(total + 1, next);
        }

        Report report(LocalDate today) {
            List<Day> series = today.minusDays(29).datesUntil(today.plusDays(1))
                    .map(day -> new Day(day.toString(), days.getOrDefault(day.toString(), 0L))).toList();
            return new Report(total, series.getLast().views(), series);
        }
    }
    public record Day(String date, long views) {}
    public record Report(long total, long today, List<Day> days) {}

    private Counts read(String json) throws JsonProcessingException {
        return json == null ? new Counts(0, Map.of()) : mapper.readValue(json, Counts.class);
    }

    // Row lock serializes increments. This update must not change the portfolio's edit time.
    @Transactional
    public void record(Long id, String token) throws JsonProcessingException {
        List<String> rows = jdbc.queryForList("""
                SELECT view_counts FROM portfolios
                WHERE id = ? AND share_token = ? AND is_public = true FOR UPDATE
                """, String.class, id, token);
        if (rows.isEmpty()) return;
        Counts next = read(rows.getFirst()).add(LocalDate.now(SEOUL));
        jdbc.update("UPDATE portfolios SET view_counts = ? WHERE id = ?", mapper.writeValueAsString(next), id);
    }

    @Transactional(readOnly = true)
    public Report report(Long id, String email) throws JsonProcessingException {
        var portfolio = portfolios.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.PORTFOLIO_NOT_FOUND));
        if (!portfolio.getProject().getUserEntity().getEmail().equals(email)) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED_PORTFOLIO_ACCESS);
        }
        return read(portfolio.getViewCounts()).report(LocalDate.now(SEOUL));
    }
}
