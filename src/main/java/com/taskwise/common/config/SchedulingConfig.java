package com.taskwise.common.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** 启用 @Scheduled(归档任务等)。 */
@Configuration
@EnableScheduling
public class SchedulingConfig {
}
