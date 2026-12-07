package com.taskwise.common.config;

import com.taskwise.engine.log.OperationLogFailureAlert;
import com.taskwise.engine.log.OperationLogRecorder;
import com.taskwise.repo.OperationLogRepository;
import java.time.Clock;
import java.util.concurrent.ThreadPoolExecutor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * 操作日志的专用异步执行器(需求 22.3)。队列满时拒绝新任务(AbortPolicy),
 * 由 {@link OperationLogRecorder} 捕获并告警,不会让业务线程阻塞或代为写库。
 */
@Configuration
@EnableAsync
public class OperationLogAsyncConfig {

    public static final String EXECUTOR_BEAN = "operationLogExecutor";

    @Bean(name = EXECUTOR_BEAN)
    public ThreadPoolTaskExecutor operationLogExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setThreadNamePrefix("op-log-");
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(2000);
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.AbortPolicy());
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(10);
        return executor;
    }

    @Bean
    public OperationLogRecorder operationLogRecorder(OperationLogRepository repository,
            @org.springframework.beans.factory.annotation.Qualifier(EXECUTOR_BEAN)
            ThreadPoolTaskExecutor operationLogExecutor, Clock clock, OperationLogFailureAlert alert) {
        return new OperationLogRecorder(repository, operationLogExecutor, clock, alert);
    }
}
