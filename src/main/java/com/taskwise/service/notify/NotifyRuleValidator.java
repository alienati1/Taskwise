package com.taskwise.service.notify;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** 通知规则的纯校验逻辑(需求 25.1-25.3),不依赖存储。 */
public final class NotifyRuleValidator {

    public static final Set<String> OBJECT_TYPES = Set.of("TICKET", "REQUIREMENT", "STORY", "TASK", "BUG");
    public static final Set<String> EVENT_TYPES = Set.of("CREATE", "STATUS_CHANGE", "NOTE", "CHANGE");
    public static final Set<String> CHANNEL_TYPES = Set.of("EMAIL", "IN_APP", "WEBHOOK");
    public static final Set<String> RACI_ROLES = Set.of("RESPONSIBLE", "ACCOUNTABLE", "CONSULTED", "INFORMED");
    public static final int NAME_MAX = 100;
    public static final int WEBHOOK_URL_MAX = 2048;

    private NotifyRuleValidator() {
    }

    /** 名称非空且不超过 100 字符;返回失败原因,合法时返回 null。 */
    public static String nameProblem(String name) {
        if (name == null || name.isBlank()) {
            return "不能为空";
        }
        if (name.length() > NAME_MAX) {
            return "长度超过 " + NAME_MAX + " 个字符";
        }
        return null;
    }

    /** 启用规则缺少的必需项(中文名称列表,按固定顺序);为空表示可启用(需求 25.2)。 */
    public static List<String> missingForEnable(int objectCount, int eventCount, int roleCount,
            boolean requesterFlag, int channelCount) {
        List<String> missing = new ArrayList<>();
        if (objectCount < 1) {
            missing.add("对象");
        }
        if (eventCount < 1) {
            missing.add("场景");
        }
        if (roleCount < 1 && !requesterFlag) {
            missing.add("接收责任角色(或通知发起人)");
        }
        if (channelCount < 1) {
            missing.add("渠道");
        }
        return missing;
    }

    /** 返回不属于 TICKET/REQUIREMENT/STORY/TASK/BUG 的对象(去重,保持顺序;null 以 "null" 报告)。 */
    public static List<String> illegalObjects(Collection<String> objects) {
        return illegal(objects, OBJECT_TYPES);
    }

    public static List<String> illegalEvents(Collection<String> events) {
        return illegal(events, EVENT_TYPES);
    }

    public static List<String> illegalRoles(Collection<String> roles) {
        return illegal(roles, RACI_ROLES);
    }

    public static List<String> illegalChannels(Collection<String> channels) {
        return illegal(channels, CHANNEL_TYPES);
    }

    private static List<String> illegal(Collection<String> values, Set<String> allowed) {
        Set<String> bad = new LinkedHashSet<>();
        if (values != null) {
            for (String v : values) {
                if (v == null || !allowed.contains(v)) {
                    bad.add(String.valueOf(v));
                }
            }
        }
        return new ArrayList<>(bad);
    }

    /** WEBHOOK URL 校验;返回失败原因,合法时返回 null。要求 http/https 且不超过 2048 字符(需求 25.6)。 */
    public static String webhookUrlProblem(String url) {
        if (url == null || url.isBlank()) {
            return "WEBHOOK 渠道必须填写 NOTIFY_WEBHOOK_URL";
        }
        if (url.length() > WEBHOOK_URL_MAX) {
            return "NOTIFY_WEBHOOK_URL 超过 " + WEBHOOK_URL_MAX + " 个字符";
        }
        String lower = url.toLowerCase(java.util.Locale.ROOT);
        if (!(lower.startsWith("http://") || lower.startsWith("https://"))) {
            return "NOTIFY_WEBHOOK_URL 必须以 http:// 或 https:// 开头";
        }
        return null;
    }
}
