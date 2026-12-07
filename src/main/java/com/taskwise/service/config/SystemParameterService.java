package com.taskwise.service.config;

import com.taskwise.common.exception.PermissionDeniedException;
import java.time.Clock;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

/**
 * 系统参数服务(需求 27)。参数值保存在内存快照中,读取始终返回最新已提交值,
 * 因此修改成功后新值只对其后发起的读取生效(27.5)。
 */
@Service
public class SystemParameterService {

    private final AdminChecker adminChecker;
    private final ApplicationEventPublisher publisher;
    private final Clock clock;
    private final Map<SystemParameter, Object> values = new EnumMap<>(SystemParameter.class);

    public SystemParameterService(AdminChecker adminChecker, ApplicationEventPublisher publisher, Clock clock) {
        this.adminChecker = adminChecker;
        this.publisher = publisher;
        this.clock = clock;
        for (SystemParameter p : SystemParameter.values()) {
            values.put(p, p.defaultValue());
        }
    }

    public synchronized Object get(SystemParameter parameter) {
        return values.get(parameter);
    }

    public int getInt(SystemParameter parameter) {
        return (Integer) get(parameter);
    }

    public boolean getBoolean(SystemParameter parameter) {
        return (Boolean) get(parameter);
    }

    public int sprintMaxActiveCount() {
        return getInt(SystemParameter.SPRINT_MAX_ACTIVE_COUNT);
    }

    public boolean releaseRequireStoryDone() {
        return getBoolean(SystemParameter.RELEASE_REQUIRE_STORY_DONE_FLAG);
    }

    public int notifyMaxRetryCount() {
        return getInt(SystemParameter.NOTIFY_MAX_RETRY_COUNT);
    }

    public int attachmentUnboundTtlHour() {
        return getInt(SystemParameter.ATTACHMENT_UNBOUND_TTL_HOUR);
    }

    /** 当前所有参数值的快照。 */
    public synchronized Map<SystemParameter, Object> getAll() {
        return new EnumMap<>(values);
    }

    /**
     * 修改参数。先校验 Admin(27.3),再校验名称、类型与范围(27.4),
     * 通过后保存并发布 CONFIG 变更事件(27.2)。任一步失败原值保持不变;
     * 若事件发布失败则回滚到原值并抛出异常。
     */
    public synchronized void update(long operatorId, String name, Object rawValue) {
        if (!adminChecker.isAdmin(operatorId)) {
            throw new PermissionDeniedException("Only Admin may modify system parameters", "ADMIN");
        }
        SystemParameter parameter = SystemParameter.byName(name).orElseThrow(() ->
                new InvalidSystemParameterException("Unknown system parameter: " + name, name, "n/a"));
        Optional<Object> normalized = parameter.normalize(rawValue);
        if (normalized.isEmpty()) {
            throw new InvalidSystemParameterException(
                    "Invalid value for " + parameter.name() + ", valid range: " + parameter.validRange(),
                    parameter.name(), parameter.validRange());
        }
        Object oldValue = values.get(parameter);
        Object newValue = normalized.get();
        values.put(parameter, newValue);
        try {
            publisher.publishEvent(new SystemParameterChangedEvent(
                    operatorId, parameter.name(), oldValue, newValue, clock.instant()));
        } catch (RuntimeException e) {
            values.put(parameter, oldValue);
            throw e;
        }
    }
}
