package com.taskwise.security;

import com.taskwise.common.exception.AuthenticationFailedException;
import com.taskwise.domain.User;
import com.taskwise.repo.UserRepository;
import java.util.Optional;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 登录:校验密码与启用状态,通过后签发 JWT。停用用户被拒绝,不签发令牌。 */
@Service
public class AuthService {
    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    /** 账号不存在时仍做一次哈希比对,避免通过耗时枚举账号。 */
    private final String dummyHash;

    public AuthService(UserRepository users, PasswordEncoder encoder, JwtService jwt) {
        this.users = users;
        this.encoder = encoder;
        this.jwt = jwt;
        this.dummyHash = encoder.encode("taskwise-dummy");
    }

    public record LoginResult(String token, long userId, long expiresInSeconds) {
    }

    @Transactional(readOnly = true)
    public LoginResult login(String accountName, String rawPassword) {
        Optional<User> found = users.findByUserAccountName(accountName);
        if (found.isEmpty()) {
            encoder.matches(rawPassword, dummyHash);
            throw new AuthenticationFailedException("账号或密码错误");
        }
        User user = found.get();
        if (!encoder.matches(rawPassword, user.getUserPassword())) {
            throw new AuthenticationFailedException("账号或密码错误");
        }
        if (!user.isUserEnabledFlag()) {
            throw new AuthenticationFailedException("账号已停用");
        }
        return new LoginResult(jwt.issue(user.getUserId()), user.getUserId(), jwt.ttl().getSeconds());
    }
}
