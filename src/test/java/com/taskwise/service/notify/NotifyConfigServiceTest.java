package com.taskwise.service.notify;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.taskwise.common.exception.DuplicateKeyException;
import com.taskwise.common.exception.PermissionDeniedException;
import com.taskwise.common.exception.ValidationFailedException;
import com.taskwise.domain.NotifyRule;
import com.taskwise.domain.NotifyRuleChannel;
import com.taskwise.domain.NotifyTemplate;
import com.taskwise.domain.Status;
import com.taskwise.repo.NotifyRuleChannelRepository;
import com.taskwise.repo.NotifyRuleEventRepository;
import com.taskwise.repo.NotifyRuleObjectRepository;
import com.taskwise.repo.NotifyRuleRepository;
import com.taskwise.repo.NotifyRuleRoleRepository;
import com.taskwise.repo.NotifyTemplateRepository;
import com.taskwise.repo.StatusRepository;
import com.taskwise.security.Operator;
import com.taskwise.security.PermissionChecker;
import com.taskwise.security.PermissionCode;
import com.taskwise.security.PermissionDataSource;
import com.taskwise.service.notify.NotifyConfigService.ChannelInput;
import com.taskwise.service.notify.NotifyConfigService.EventInput;
import com.taskwise.service.notify.NotifyConfigService.RuleInput;
import com.taskwise.service.notify.NotifyConfigService.RuleView;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

class NotifyConfigServiceTest {

    private static final Operator CONFIG = new Operator(1L);
    private static final Operator OTHER = new Operator(2L);
    private static final long PROJECT = 10L;

    private final NotifyRuleRepository rules = mock(NotifyRuleRepository.class);
    private final NotifyRuleObjectRepository objects = mock(NotifyRuleObjectRepository.class);
    private final NotifyRuleEventRepository events = mock(NotifyRuleEventRepository.class);
    private final NotifyRuleRoleRepository roles = mock(NotifyRuleRoleRepository.class);
    private final NotifyRuleChannelRepository channels = mock(NotifyRuleChannelRepository.class);
    private final NotifyTemplateRepository templates = mock(NotifyTemplateRepository.class);
    private final StatusRepository statuses = mock(StatusRepository.class);
    private final NotifySecretCipher cipher = new NotifySecretCipher(new byte[32]);
    private final PermissionChecker permissions = new PermissionChecker(new PermissionDataSource() {
        @Override
        public boolean isActiveUser(long userId) {
            return true;
        }

        @Override
        public boolean isOrgAdmin(long userId) {
            return false;
        }

        @Override
        public Set<PermissionCode> projectPermissions(long userId, long projectId) {
            return userId == 1L && projectId == PROJECT ? Set.of(PermissionCode.PROJECT_CONFIG) : Set.of();
        }
    });
    private final NotifyConfigService service = new NotifyConfigService(rules, objects, events, roles, channels,
            templates, statuses, cipher, permissions);

    private static NotifyTemplate template(long id, String channel) {
        NotifyTemplate t = new NotifyTemplate(PROJECT, "t" + id, channel, null, "{OBJECT_ID}");
        ReflectionTestUtils.setField(t, "notifyTemplateId", id);
        return t;
    }

    @BeforeEach
    void setUp() {
        when(rules.saveAndFlush(any(NotifyRule.class))).thenAnswer(i -> {
            NotifyRule r = i.getArgument(0);
            if (r.getNotifyRuleId() == null) {
                ReflectionTestUtils.setField(r, "notifyRuleId", 100L);
            }
            return r;
        });
        when(templates.saveAndFlush(any(NotifyTemplate.class))).thenAnswer(i -> i.getArgument(0));
        when(templates.findById(1L)).thenReturn(Optional.of(template(1, "EMAIL")));
        when(templates.findById(2L)).thenReturn(Optional.of(template(2, "WEBHOOK")));
    }

    private static RuleInput rule(String name, boolean enabled, List<String> objs, List<EventInput> evs,
            List<String> rs, List<ChannelInput> chs) {
        return new RuleInput(name, false, enabled, objs, evs, rs, chs);
    }

    private static RuleInput validRule() {
        return rule("规则", true, List.of("STORY"), List.of(new EventInput("CREATE", "")), List.of("RESPONSIBLE"),
                List.of(new ChannelInput("EMAIL", 1L, null, null)));
    }

    // ---------------------------------------------------------------- 模板

    @Test
    void templateWithIllegalPlaceholdersRejectedListingAll() {
        assertThatThrownBy(() -> service.createTemplate(CONFIG, PROJECT, "n", "EMAIL", "{A}", "{OBJECT_ID} {B}"))
                .isInstanceOf(ValidationFailedException.class)
                .hasMessageContaining("{A}").hasMessageContaining("{B}");
        verify(templates, never()).saveAndFlush(any());
    }

    @Test
    void webhookTemplateJsonBodySavedWithNullSubject() {
        NotifyTemplate t = service.createTemplate(CONFIG, PROJECT, "n", "WEBHOOK", null,
                "{\"id\":\"{OBJECT_ID}\"}");
        assertThat(t.getNotifyTemplateSubject()).isNull();
    }

    @Test
    void templateNameEmptyTooLongOrDuplicateRejected() {
        assertThatThrownBy(() -> service.createTemplate(CONFIG, PROJECT, " ", "EMAIL", null, "b"))
                .isInstanceOf(ValidationFailedException.class);
        assertThatThrownBy(() -> service.createTemplate(CONFIG, PROJECT, "a".repeat(101), "EMAIL", null, "b"))
                .isInstanceOf(ValidationFailedException.class);
        when(templates.findByProjectIdAndNotifyTemplateName(PROJECT, "dup"))
                .thenReturn(Optional.of(template(9, "EMAIL")));
        assertThatThrownBy(() -> service.createTemplate(CONFIG, PROJECT, "dup", "EMAIL", null, "b"))
                .isInstanceOf(DuplicateKeyException.class);
        verify(templates, never()).saveAndFlush(any());
    }

    @Test
    void referencedTemplateCannotBeDeleted() {
        NotifyRule r = new NotifyRule(PROJECT, "引用规则", false, true);
        ReflectionTestUtils.setField(r, "notifyRuleId", 100L);
        when(templates.findById(1L)).thenReturn(Optional.of(template(1, "EMAIL")));
        when(channels.findByNotifyTemplateId(1L))
                .thenReturn(List.of(new NotifyRuleChannel(100L, "EMAIL", 1L, null, null)));
        when(rules.findByNotifyRuleIdIn(any())).thenReturn(List.of(r));
        assertThatThrownBy(() -> service.deleteTemplate(CONFIG, 1L))
                .isInstanceOf(ValidationFailedException.class).hasMessageContaining("引用规则");
        verify(templates, never()).saveAndFlush(any());
    }

    @Test
    void unreferencedTemplateDeleted() {
        service.deleteTemplate(CONFIG, 1L);
        verify(templates).saveAndFlush(any(NotifyTemplate.class));
    }

    @Test
    void templateWritesRequireProjectConfig() {
        assertThatThrownBy(() -> service.createTemplate(OTHER, PROJECT, "n", "EMAIL", null, "b"))
                .isInstanceOf(PermissionDeniedException.class);
        assertThatThrownBy(() -> service.deleteTemplate(OTHER, 1L)).isInstanceOf(PermissionDeniedException.class);
        verify(templates, never()).saveAndFlush(any());
    }

    // ---------------------------------------------------------------- 规则

    @Test
    void validEnabledRuleSaved() {
        RuleView v = service.createRule(CONFIG, PROJECT, validRule());
        assertThat(v.rule().isNotifyRuleEnabledFlag()).isTrue();
        verify(channels).saveAndFlush(any(NotifyRuleChannel.class));
    }

    @Test
    void ruleNameRulesEnforced() {
        RuleInput empty = rule("", false, List.of(), List.of(), List.of(), List.of());
        assertThatThrownBy(() -> service.createRule(CONFIG, PROJECT, empty))
                .isInstanceOf(ValidationFailedException.class);
        when(rules.findByProjectIdAndNotifyRuleName(PROJECT, "规则"))
                .thenReturn(Optional.of(new NotifyRule(PROJECT, "规则", false, true)));
        assertThatThrownBy(() -> service.createRule(CONFIG, PROJECT, validRule()))
                .isInstanceOf(DuplicateKeyException.class);
        verify(rules, never()).saveAndFlush(any());
    }

    @Test
    void enablingIncompleteRuleRejectedNamingMissingItems() {
        RuleInput in = rule("r", true, List.of("STORY"), List.of(), List.of(), List.of());
        assertThatThrownBy(() -> service.createRule(CONFIG, PROJECT, in))
                .isInstanceOf(ValidationFailedException.class)
                .hasMessageContaining("场景").hasMessageContaining("渠道");
        verify(rules, never()).saveAndFlush(any());
    }

    @Test
    void incompleteRuleCanBeSavedDisabled() {
        RuleView v = service.createRule(CONFIG, PROJECT, rule("r", false, List.of(), List.of(), List.of(),
                List.of()));
        assertThat(v.rule().isNotifyRuleEnabledFlag()).isFalse();
    }

    @Test
    void illegalObjectRejected() {
        RuleInput in = rule("r", false, List.of("TICKET", "SPRINT"), List.of(), List.of(), List.of());
        assertThatThrownBy(() -> service.createRule(CONFIG, PROJECT, in))
                .isInstanceOf(ValidationFailedException.class).hasMessageContaining("SPRINT");
    }

    @Test
    void channelTemplateMismatchAndDuplicateChannelRejected() {
        RuleInput mismatch = rule("r", false, List.of("STORY"), List.of(), List.of(),
                List.of(new ChannelInput("IN_APP", 1L, null, null)));
        assertThatThrownBy(() -> service.createRule(CONFIG, PROJECT, mismatch))
                .isInstanceOf(ValidationFailedException.class).hasMessageContaining("IN_APP");
        RuleInput dup = rule("r", false, List.of("STORY"), List.of(), List.of(),
                List.of(new ChannelInput("EMAIL", 1L, null, null), new ChannelInput("EMAIL", 1L, null, null)));
        assertThatThrownBy(() -> service.createRule(CONFIG, PROJECT, dup))
                .isInstanceOf(ValidationFailedException.class).hasMessageContaining("EMAIL");
        verify(rules, never()).saveAndFlush(any());
    }

    @Test
    void statusChangeTargetStatusValidated() {
        when(statuses.findByProjectIdAndStatusObjectTypeAndStatusCode(PROJECT, "STORY", "DONE"))
                .thenReturn(Optional.of(new Status(PROJECT, "STORY", "DONE", "完成", "DONE", false, 0)));
        RuleInput bad = rule("r", false, List.of("STORY"), List.of(new EventInput("STATUS_CHANGE", "NOPE")),
                List.of(), List.of());
        assertThatThrownBy(() -> service.createRule(CONFIG, PROJECT, bad))
                .isInstanceOf(ValidationFailedException.class).hasMessageContaining("NOPE");
        RuleInput any = rule("r", false, List.of("STORY"), List.of(new EventInput("STATUS_CHANGE", "")),
                List.of(), List.of());
        assertThat(service.createRule(CONFIG, PROJECT, any).events()).hasSize(1);
        RuleInput ok = rule("r2", false, List.of("STORY"), List.of(new EventInput("STATUS_CHANGE", "DONE")),
                List.of(), List.of());
        assertThat(service.createRule(CONFIG, PROJECT, ok).events().get(0).toStatus()).isEqualTo("DONE");
        RuleInput onNote = rule("r3", false, List.of("STORY"), List.of(new EventInput("NOTE", "DONE")),
                List.of(), List.of());
        assertThatThrownBy(() -> service.createRule(CONFIG, PROJECT, onNote))
                .isInstanceOf(ValidationFailedException.class);
    }

    @Test
    void taskStatusCodesComeFromFixedEnum() {
        RuleInput ok = rule("r", false, List.of("TASK"), List.of(new EventInput("STATUS_CHANGE", "BLOCKED")),
                List.of(), List.of());
        assertThat(service.createRule(CONFIG, PROJECT, ok).events()).hasSize(1);
    }

    @Test
    void webhookRequiresUrlAndSecretIsEncryptedAndNotEchoed() {
        RuleInput noUrl = rule("r", false, List.of("STORY"), List.of(), List.of(),
                List.of(new ChannelInput("WEBHOOK", 2L, " ", "s")));
        assertThatThrownBy(() -> service.createRule(CONFIG, PROJECT, noUrl))
                .isInstanceOf(ValidationFailedException.class);

        RuleInput in = rule("r", false, List.of("STORY"), List.of(), List.of(),
                List.of(new ChannelInput("WEBHOOK", 2L, "https://example.com/hook", "plain-secret")));
        RuleView v = service.createRule(CONFIG, PROJECT, in);
        ArgumentCaptor<NotifyRuleChannel> cap = ArgumentCaptor.forClass(NotifyRuleChannel.class);
        verify(channels).saveAndFlush(cap.capture());
        String stored = cap.getValue().getNotifyWebhookSecret();
        assertThat(stored).isNotNull().isNotEqualTo("plain-secret");
        assertThat(cipher.decrypt(stored)).isEqualTo("plain-secret");
        assertThat(v.channels().get(0).secretConfigured()).isTrue();
        assertThat(v.channels().get(0).toString()).doesNotContain("plain-secret").doesNotContain(stored);
    }

    @Test
    void ruleWritesRequireProjectConfig() {
        assertThatThrownBy(() -> service.createRule(OTHER, PROJECT, validRule()))
                .isInstanceOf(PermissionDeniedException.class);
        verify(rules, never()).saveAndFlush(any());
    }

    @Test
    void enableChecksRequiredItems() {
        NotifyRule r = new NotifyRule(PROJECT, "r", false, false);
        ReflectionTestUtils.setField(r, "notifyRuleId", 100L);
        when(rules.findById(100L)).thenReturn(Optional.of(r));
        assertThatThrownBy(() -> service.setEnabled(CONFIG, 100L, true))
                .isInstanceOf(ValidationFailedException.class);
        assertThat(r.isNotifyRuleEnabledFlag()).isFalse();
        service.setEnabled(CONFIG, 100L, false);
        verify(rules).saveAndFlush(r);
    }
}
