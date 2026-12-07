package com.taskwise.engine.status;

import com.taskwise.common.exception.InvalidTransitionException;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * 固定枚举对象(迭代、发布、任务、测试用例、测试报告)的白名单状态机。纯函数,无外部依赖。
 * 不在白名单内的流转(含相同状态、未知状态)一律拒绝。
 */
public final class FixedStateMachine {

    /** 迭代。 */
    public static final FixedStateMachine SPRINT = of(Map.of(
            "PLANNED", Set.of("ACTIVE", "CANCELLED"),
            "ACTIVE", Set.of("COMPLETED", "CANCELLED")));

    /** 发布。 */
    public static final FixedStateMachine RELEASE = of(Map.of(
            "PLANNED", Set.of("READY", "CANCELLED"),
            "READY", Set.of("RELEASED", "CANCELLED"),
            "RELEASED", Set.of("ROLLED_BACK")));

    /** 任务(需求 9.3)。DONE → IN_PROGRESS 的重新打开由任务服务单独处理,不在此白名单内。 */
    public static final FixedStateMachine TASK = of(Map.of(
            "TODO", Set.of("IN_PROGRESS", "CANCELLED"),
            "IN_PROGRESS", Set.of("DONE", "BLOCKED", "CANCELLED"),
            "BLOCKED", Set.of("IN_PROGRESS", "CANCELLED")));

    /** 测试用例(需求 11.9)。 */
    public static final FixedStateMachine TEST_CASE = of(Map.of(
            "DRAFT", Set.of("READY"),
            "READY", Set.of("DEPRECATED")));

    /** 测试报告(需求 13.5)。 */
    public static final FixedStateMachine TEST_REPORT = of(Map.of(
            "DRAFT", Set.of("PUBLISHED")));

    private final Map<String, Set<String>> allowed;

    private FixedStateMachine(Map<String, Set<String>> allowed) {
        this.allowed = allowed;
    }

    public static FixedStateMachine of(Map<String, Set<String>> allowed) {
        Map<String, Set<String>> copy = new HashMap<>();
        allowed.forEach((from, tos) -> copy.put(from, Set.copyOf(tos)));
        return new FixedStateMachine(Map.copyOf(copy));
    }

    public boolean canTransition(String from, String to) {
        return from != null && to != null && allowed.getOrDefault(from, Set.of()).contains(to);
    }

    /** 不允许时抛出 InvalidTransitionException,消息与详情包含当前状态与目标状态。 */
    public void requireTransition(String from, String to) {
        if (!canTransition(from, to)) {
            throw new InvalidTransitionException(
                    "当前状态 " + from + " 不允许流转到 " + to, from, to);
        }
    }

    /** 从 from 可到达的目标状态。 */
    public Set<String> targetsOf(String from) {
        return allowed.getOrDefault(from, Set.of());
    }
}
