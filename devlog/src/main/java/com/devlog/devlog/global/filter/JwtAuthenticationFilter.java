package com.devlog.devlog.global.filter;

import com.devlog.devlog.auth.service.LoginSessions;
import com.devlog.devlog.global.provider.JwtTokenProvider;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataAccessException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {
    private final JwtTokenProvider tokens;
    private final LoginSessions sessions;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String authorization = request.getHeader("Authorization");
        if (authorization != null && authorization.startsWith("Bearer ")) {
            try {
                tokens.readAccess(authorization.substring(7))
                        .filter(user -> sessions.isCurrent(user.email(), user.sessionId()))
                        .ifPresent(user -> {
                            var auth = new UsernamePasswordAuthenticationToken(user.email(), null,
                                    List.of(new SimpleGrantedAuthority(user.role().name())));
                            var context = SecurityContextHolder.createEmptyContext();
                            context.setAuthentication(auth);
                            SecurityContextHolder.setContext(context);
                        });
            } catch (DataAccessException unavailable) {
                response.setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
                response.setContentType("application/json;charset=UTF-8");
                response.getWriter().write("{\"status\":\"ERROR\",\"message\":\"잠시 후 다시 시도해 주세요.\"}");
                return;
            }
        }
        chain.doFilter(request, response);
    }
}
