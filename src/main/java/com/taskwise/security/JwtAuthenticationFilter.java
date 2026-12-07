package com.taskwise.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Optional;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 解析 Authorization: Bearer 令牌,令牌有效且用户仍处于启用状态时,
 * 将 {@link Operator} 作为主体放入安全上下文。无效令牌不设置认证,由后续规则返回 401。
 */
public class JwtAuthenticationFilter extends OncePerRequestFilter {
    private static final String PREFIX = "Bearer ";

    private final JwtService jwtService;
    private final PermissionDataSource dataSource;

    public JwtAuthenticationFilter(JwtService jwtService, PermissionDataSource dataSource) {
        this.jwtService = jwtService;
        this.dataSource = dataSource;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith(PREFIX)) {
            Optional<Long> userId = jwtService.parseUserId(header.substring(PREFIX.length()).trim());
            if (userId.isPresent() && dataSource.isActiveUser(userId.get())) {
                var auth = new UsernamePasswordAuthenticationToken(new Operator(userId.get()), null, List.of());
                SecurityContextHolder.getContext().setAuthentication(auth);
            }
        }
        chain.doFilter(request, response);
    }
}
