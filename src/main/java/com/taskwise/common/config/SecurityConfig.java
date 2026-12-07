package com.taskwise.common.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.taskwise.common.error.ErrorCode;
import com.taskwise.common.error.ErrorResponse;
import com.taskwise.security.JwtAuthenticationFilter;
import com.taskwise.security.JwtService;
import com.taskwise.security.PermissionChecker;
import com.taskwise.security.PermissionDataSource;
import jakarta.servlet.http.HttpServletResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * 无状态 JWT 认证:登录接口公开,其余请求必须已认证。
 * JWT 密钥来自配置 taskwise.security.jwt.secret(环境变量 JWT_SECRET),至少 32 字节,不提供默认值。
 */
@Configuration
public class SecurityConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public JwtService jwtService(
            @Value("${taskwise.security.jwt.secret:}") String secret,
            @Value("${taskwise.security.jwt.ttl-minutes:120}") long ttlMinutes,
            Clock clock) {
        return new JwtService(secret.getBytes(StandardCharsets.UTF_8), Duration.ofMinutes(ttlMinutes), clock);
    }

    @Bean
    public PermissionChecker permissionChecker(PermissionDataSource dataSource) {
        return new PermissionChecker(dataSource);
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http, JwtService jwtService,
            PermissionDataSource dataSource, ObjectMapper objectMapper) throws Exception {
        http.csrf(AbstractHttpConfigurer::disable)
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(a -> a
                .requestMatchers(HttpMethod.POST, "/api/auth/login").permitAll()
                .anyRequest().authenticated())
            .exceptionHandling(e -> e
                .authenticationEntryPoint((req, res, ex) ->
                    writeError(objectMapper, res, ErrorCode.AUTHENTICATION_FAILED, "未登录或令牌无效"))
                .accessDeniedHandler((req, res, ex) ->
                    writeError(objectMapper, res, ErrorCode.PERMISSION_DENIED, "权限不足")))
            .addFilterBefore(new JwtAuthenticationFilter(jwtService, dataSource),
                UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    private static void writeError(ObjectMapper mapper, HttpServletResponse res, ErrorCode code, String message)
            throws java.io.IOException {
        res.setStatus(code.status().value());
        res.setContentType(MediaType.APPLICATION_JSON_VALUE);
        res.setCharacterEncoding(StandardCharsets.UTF_8.name());
        mapper.writeValue(res.getWriter(), ErrorResponse.of(code, message, null));
    }
}
