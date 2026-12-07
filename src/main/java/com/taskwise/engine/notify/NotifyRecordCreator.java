package com.taskwise.engine.notify;

import com.taskwise.domain.NotifyRecord;
import com.taskwise.domain.NotifyRule;
import com.taskwise.domain.NotifyRuleChannel;
import com.taskwise.domain.NotifyRuleEvent;
import com.taskwise.domain.NotifyRuleObject;
import com.taskwise.domain.NotifyRuleRole;
import com.taskwise.domain.NotifyTemplate;
import com.taskwise.domain.Raci;
import com.taskwise.domain.User;
import com.taskwise.engine.notify.NotifyPlanner.ChannelSpec;
import com.taskwise.engine.notify.NotifyPlanner.Planned;
import com.taskwise.engine.notify.NotifyPlanner.RuleSpec;
import com.taskwise.engine.notify.NotifyRuleMatcher.EventSpec;
import com.taskwise.repo.NotifyRecordRepository;
import com.taskwise.repo.NotifyRuleChannelRepository;
import com.taskwise.repo.NotifyRuleEventRepository;
import com.taskwise.repo.NotifyRuleObjectRepository;
import com.taskwise.repo.NotifyRuleRepository;
import com.taskwise.repo.NotifyRuleRoleRepository;
import com.taskwise.repo.NotifyTemplateRepository;
import com.taskwise.repo.RaciRepository;
import com.taskwise.repo.UserRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Matches rules, resolves and de-duplicates recipients, renders templates and persists the
 * NOTIFY_RECORD rows (status PENDING). Sending is done separately by {@link NotifyDeliveryService}.
 */
@Service
public class NotifyRecordCreator {

    private static final int SUBJECT_MAX = 500;

    private final NotifyRuleRepository ruleRepository;
    private final NotifyRuleObjectRepository objectRepository;
    private final NotifyRuleEventRepository eventRepository;
    private final NotifyRuleRoleRepository roleRepository;
    private final NotifyRuleChannelRepository channelRepository;
    private final NotifyTemplateRepository templateRepository;
    private final RaciRepository raciRepository;
    private final UserRepository userRepository;
    private final NotifyRecordRepository recordRepository;
    private final Clock clock;
    private final String baseUrl;

    @Autowired
    public NotifyRecordCreator(NotifyRuleRepository ruleRepository, NotifyRuleObjectRepository objectRepository,
            NotifyRuleEventRepository eventRepository, NotifyRuleRoleRepository roleRepository,
            NotifyRuleChannelRepository channelRepository, NotifyTemplateRepository templateRepository,
            RaciRepository raciRepository, UserRepository userRepository, NotifyRecordRepository recordRepository,
            Clock clock, @Value("${taskwise.notify.base-url:}") String baseUrl) {
        this.ruleRepository = ruleRepository;
        this.objectRepository = objectRepository;
        this.eventRepository = eventRepository;
        this.roleRepository = roleRepository;
        this.channelRepository = channelRepository;
        this.templateRepository = templateRepository;
        this.raciRepository = raciRepository;
        this.userRepository = userRepository;
        this.recordRepository = recordRepository;
        this.clock = clock;
        this.baseUrl = baseUrl == null ? "" : baseUrl.trim();
    }

    private record Matched(Long ruleId, Set<Long> candidates, List<ChannelSpec> channels) {
    }

    /** Creates the records for one domain event and returns their ids (empty if nothing matched). */
    @Transactional
    public List<Long> createRecords(NotifyDomainEvent event) {
        if (event == null || event.projectId() == null || event.objectId() == null
                || event.objectType() == null || event.eventType() == null) {
            return List.of();
        }
        List<Matched> matched = new ArrayList<>();
        List<Raci> raciRows = null;
        for (NotifyRule rule : ruleRepository.findByProjectIdOrderByNotifyRuleIdAsc(event.projectId())) {
            if (!rule.isNotifyRuleEnabledFlag()) {
                continue;
            }
            Long ruleId = rule.getNotifyRuleId();
            List<String> objects = objectRepository.findByNotifyRuleId(ruleId).stream()
                    .map(NotifyRuleObject::getNotifyObjectType).toList();
            List<EventSpec> events = eventRepository.findByNotifyRuleId(ruleId).stream()
                    .map((NotifyRuleEvent e) -> new EventSpec(e.getNotifyEventType(), e.getNotifyEventToStatus()))
                    .toList();
            if (!NotifyRuleMatcher.matches(event, objects, events)) {
                continue;
            }
            List<ChannelSpec> channels = channelRepository.findByNotifyRuleId(ruleId).stream()
                    .map((NotifyRuleChannel c) -> new ChannelSpec(c.getNotifyChannelType(),
                            c.getNotifyTemplateId(), c.getNotifyWebhookUrl()))
                    .toList();
            if (channels.isEmpty()) {
                continue;
            }
            Set<String> roles = new HashSet<>();
            for (NotifyRuleRole r : roleRepository.findByNotifyRuleId(ruleId)) {
                roles.add(r.getRaciRole());
            }
            if (raciRows == null) {
                raciRows = raciRepository.findByObjectTypeAndObjectId(event.objectType(), event.objectId());
            }
            Set<Long> candidates = NotifyRecipientResolver.candidates(raciRows, roles,
                    rule.isNotifyRuleRequesterFlag(), event.requesterId());
            matched.add(new Matched(ruleId, candidates, channels));
        }
        if (matched.isEmpty()) {
            return List.of();
        }

        Set<Long> allCandidates = new LinkedHashSet<>();
        for (Matched m : matched) {
            allCandidates.addAll(m.candidates());
        }
        Set<Long> enabledUsers = new HashSet<>();
        if (!allCandidates.isEmpty()) {
            for (User u : userRepository.findAllById(allCandidates)) {
                if (u.isUserEnabledFlag()) {
                    enabledUsers.add(u.getUserId());
                }
            }
        }
        List<RuleSpec> specs = new ArrayList<>();
        for (Matched m : matched) {
            specs.add(new RuleSpec(m.ruleId(), NotifyRecipientResolver.retainEnabled(m.candidates(), enabledUsers),
                    m.channels()));
        }
        List<Planned> planned = NotifyPlanner.plan(specs);
        if (planned.isEmpty()) {
            return List.of();
        }

        Map<String, String> values = placeholderValues(event);
        Map<Long, NotifyTemplate> templates = new HashMap<>();
        List<Long> ids = new ArrayList<>();
        for (Planned p : planned) {
            NotifyTemplate t = templates.computeIfAbsent(p.templateId(),
                    id -> templateRepository.findById(id).orElse(null));
            if (t == null) {
                continue;
            }
            boolean webhook = NotifyRecord.CHANNEL_WEBHOOK.equals(p.channelType());
            String subject = webhook ? null
                    : truncate(NotifyTemplateRenderer.render(t.getNotifyTemplateSubject(), values, false));
            String body = NotifyTemplateRenderer.render(t.getNotifyTemplateBody(), values, webhook);
            NotifyRecord saved = recordRepository.save(new NotifyRecord(p.ruleId(), p.userId(), p.channelType(),
                    event.objectType(), event.objectId(), event.eventType(), subject, body));
            ids.add(saved.getNotifyRecordId());
        }
        return ids;
    }

    Map<String, String> placeholderValues(NotifyDomainEvent event) {
        Map<String, String> v = new HashMap<>();
        v.put("OBJECT_TYPE", nz(event.objectType()));
        v.put("OBJECT_ID", String.valueOf(event.objectId()));
        v.put("OBJECT_TITLE", nz(event.title()));
        v.put("OBJECT_URL", baseUrl + "/" + event.objectType().toLowerCase() + "/" + event.objectId());
        v.put("EVENT_TYPE", nz(event.eventType()));
        v.put("EVENT_TIME", LocalDateTime.now(clock).format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));
        v.put("OPERATOR_NAME", operatorName(event.operatorId()));
        v.put("FROM_STATUS", nz(event.fromStatus()));
        v.put("TO_STATUS", nz(event.toStatus()));
        v.put("NOTE_BODY", nz(event.noteBody()));
        v.put("STORY_VERSION", nz(event.storyVersion()));
        return v;
    }

    private String operatorName(Long operatorId) {
        if (operatorId == null) {
            return "";
        }
        return userRepository.findById(operatorId)
                .map(u -> u.getUserNickname() != null && !u.getUserNickname().isBlank()
                        ? u.getUserNickname() : nz(u.getUserAccountName()))
                .orElse("");
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }

    private static String truncate(String s) {
        return s != null && s.length() > SUBJECT_MAX ? s.substring(0, SUBJECT_MAX) : s;
    }
}
