package com.taskwise.common.config;

import com.taskwise.security.PermissionChecker;
import com.taskwise.security.TaskwisePermissionEvaluator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Role;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.security.access.expression.method.DefaultMethodSecurityExpressionHandler;
import org.springframework.security.access.expression.method.MethodSecurityExpressionHandler;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;

/** 启用 @PreAuthorize,并让 hasPermission(...) 使用自定义评估器。 */
@Configuration
@EnableMethodSecurity
public class MethodSecurityConfig {

    @Bean
    @Role(BeanDefinition.ROLE_INFRASTRUCTURE)
    static MethodSecurityExpressionHandler methodSecurityExpressionHandler(
            org.springframework.beans.factory.ObjectProvider<PermissionChecker> checker) {
        DefaultMethodSecurityExpressionHandler handler = new DefaultMethodSecurityExpressionHandler();
        handler.setPermissionEvaluator(new LazyPermissionEvaluator(checker));
        return handler;
    }

    /** 延迟获取 PermissionChecker,避免基础设施 Bean 过早初始化业务 Bean。 */
    private static final class LazyPermissionEvaluator implements org.springframework.security.access.PermissionEvaluator {
        private final org.springframework.beans.factory.ObjectProvider<PermissionChecker> checker;
        private volatile TaskwisePermissionEvaluator delegate;

        LazyPermissionEvaluator(org.springframework.beans.factory.ObjectProvider<PermissionChecker> checker) {
            this.checker = checker;
        }

        private TaskwisePermissionEvaluator delegate() {
            TaskwisePermissionEvaluator d = delegate;
            if (d == null) {
                d = new TaskwisePermissionEvaluator(checker.getObject());
                delegate = d;
            }
            return d;
        }

        @Override
        public boolean hasPermission(org.springframework.security.core.Authentication a, Object t, Object p) {
            return delegate().hasPermission(a, t, p);
        }

        @Override
        public boolean hasPermission(org.springframework.security.core.Authentication a,
                java.io.Serializable id, String type, Object p) {
            return delegate().hasPermission(a, id, type, p);
        }
    }
}
