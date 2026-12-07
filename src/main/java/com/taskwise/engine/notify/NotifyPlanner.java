package com.taskwise.engine.notify;

import com.taskwise.domain.NotifyRecord;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Pure planner that turns matched rules (with their recipients already resolved and filtered) into
 * the list of notifications to create.
 *
 * <ul>
 *   <li>EMAIL / IN_APP: one notification per (user, channel) across all matching rules; the first
 *       rule (in the given order) wins. No recipients means no notification (26.12).</li>
 *   <li>WEBHOOK: one notification per event and webhook URL with a null user, even without
 *       recipients.</li>
 * </ul>
 */
public final class NotifyPlanner {

    public record ChannelSpec(String channelType, Long templateId, String webhookUrl) {
    }

    /** A matched rule. {@code recipients} are enabled users, already de-duplicated. */
    public record RuleSpec(Long ruleId, Set<Long> recipients, List<ChannelSpec> channels) {
    }

    public record Planned(Long ruleId, Long userId, String channelType, Long templateId) {
    }

    private NotifyPlanner() {
    }

    public static List<Planned> plan(List<RuleSpec> rules) {
        Map<String, Planned> byKey = new LinkedHashMap<>();
        for (RuleSpec rule : rules) {
            Set<Long> recipients = rule.recipients() == null ? Set.of() : new LinkedHashSet<>(rule.recipients());
            for (ChannelSpec ch : rule.channels()) {
                if (NotifyRecord.CHANNEL_WEBHOOK.equals(ch.channelType())) {
                    String key = "WEBHOOK|" + ch.webhookUrl();
                    byKey.putIfAbsent(key, new Planned(rule.ruleId(), null, ch.channelType(), ch.templateId()));
                    continue;
                }
                for (Long userId : recipients) {
                    String key = ch.channelType() + "|" + userId;
                    byKey.putIfAbsent(key, new Planned(rule.ruleId(), userId, ch.channelType(), ch.templateId()));
                }
            }
        }
        return new ArrayList<>(byKey.values());
    }
}
