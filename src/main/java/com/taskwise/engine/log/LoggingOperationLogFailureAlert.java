package com.taskwise.engine.log;

import java.util.concurrent.atomic.AtomicLong;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** 默认告警:立即输出 ERROR 日志(远小于 60 秒)并累加计数,计数可被指标采集。 */
@Component
public class LoggingOperationLogFailureAlert implements OperationLogFailureAlert {

    private static final Logger LOG = LoggerFactory.getLogger(LoggingOperationLogFailureAlert.class);

    private final AtomicLong failures = new AtomicLong();

    @Override
    public void onWriteFailure(OperationLogEntry entry, Throwable cause) {
        failures.incrementAndGet();
        try {
            LOG.error("ALERT operation log write failed: type={}, page={}, userId={}, traceId={}",
                    entry == null ? null : entry.type(),
                    entry == null ? null : entry.page(),
                    entry == null ? null : entry.userId(),
                    entry == null ? null : entry.traceId(),
                    cause);
        } catch (RuntimeException ignored) {
            // 告警自身不得影响业务
        }
    }

    /** 自启动以来的写入失败次数。 */
    public long failureCount() {
        return failures.get();
    }
}
