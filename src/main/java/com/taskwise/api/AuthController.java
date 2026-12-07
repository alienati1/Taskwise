package com.taskwise.api;

import com.taskwise.security.AuthService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    public record LoginRequest(@NotBlank String accountName, @NotBlank String password) {
    }

    public record LoginResponse(String token, String tokenType, long userId, long expiresInSeconds) {
    }

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        AuthService.LoginResult r = authService.login(request.accountName(), request.password());
        return new LoginResponse(r.token(), "Bearer", r.userId(), r.expiresInSeconds());
    }
}
