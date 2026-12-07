package com.taskwise.common.config;

import java.time.Clock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** 可注入的时钟。测试中可用 Clock.fixed(...) 或自定义 Bean 覆盖。 */
@Configuration
public class ClockConfig {
    @Bean
    @ConditionalOnMissingBean(Clock.class)
    public Clock clock() {
        return Clock.systemUTC();
    }
}
