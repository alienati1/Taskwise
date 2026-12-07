package com.taskwise.security;

import java.util.Optional;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/** 从安全上下文读取当前 {@link Operator}。 */
public final class OperatorContext {
    private OperatorContext() {
    }

    public static Optional<Operator> currentOptional() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && auth.getPrincipal() instanceof Operator op) {
            return Optional.of(op);
        }
        return Optional.empty();
    }

    public static Operator current() {
        return currentOptional().orElseThrow(() -> new IllegalStateException("No authenticated operator"));
    }
}
