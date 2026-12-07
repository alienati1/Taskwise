package com.taskwise.engine.notify;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * Dedicated executor for notification work (separate from "operationLogExecutor"). When the queue
 * is full the task is dropped with an error log instead of blocking or failing the business thread.
 * {@code @EnableAsync} is already declared by OperationLogAsyncConfig.
 */
@Configuration
public class NotifyAsyncConfig {

    public static final String EXECUTOR_BEAN = "notifyExecutor";

    private static final Logger LOG = LoggerFactory.getLogger(NotifyAsyncConfig.class);

    @Bean(name = EXECUTOR_BEAN)
    public ThreadPoolTaskExecutor notifyExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setThreadNamePrefix("notify-");
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(1000);
        executor.setRejectedExecutionHandler(
                (task, pool) -> LOG.error("notify executor queue full, notification task dropped"));
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(10);
        return executor;
    }
}
