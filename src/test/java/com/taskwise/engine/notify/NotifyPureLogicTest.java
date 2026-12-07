package com.taskwise.engine.notify;

import static org.assertj.core.api.Assertions.assertThat;

import com.taskwise.domain.NotifyRecord;
import com.taskwise.domain.Raci;
import com.taskwise.engine.notify.NotifyPlanner.ChannelSpec;
import com.taskwise.engine.notify.NotifyPlanner.Planned;
import com.taskwise.engine.notify.NotifyPlanner.RuleSpec;
import com.taskwise.engine.notify.NotifyRetryStateMachine.State;
import com.taskwise.engine.notify.NotifyRuleMatcher.EventSpec;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class NotifyPureLogicTest {

    private static NotifyDomainEvent event(String type, String toStatus) {
        return new NotifyDomainEvent(type, "STORY", 5L, 1L, "TODO", toStatus, 9L, null, null, "t", null);
    }

    @Test
    void matcherHonoursObjectEventAndAnyStatus() {
        List<String> objects = List.of("STORY");
        assertThat(NotifyRuleMatcher.matches(event("STATUS_CHANGE", "DONE"), objects,
                List.of(new EventSpec("STATUS_CHANGE", "")))).isTrue();
        assertThat(NotifyRuleMatcher.matches(event("STATUS_CHANGE", "DONE"), objects,
                List.of(new EventSpec("STATUS_CHANGE", "DONE")))).isTrue();
        assertThat(NotifyRuleMatcher.matches(event("STATUS_CHANGE", "DOING"), objects,
                List.of(new EventSpec("STATUS_CHANGE", "DONE")))).isFalse();
        assertThat(NotifyRuleMatcher.matches(event("NOTE", null), objects,
                List.of(new EventSpec("STATUS_CHANGE", "")))).isFalse();
        assertThat(NotifyRuleMatcher.matches(event("CREATE", null), List.of("BUG"),
                List.of(new EventSpec("CREATE", "")))).isFalse();
    }

    @Test
    void resolverFiltersByRoleDedupsAndAddsRequesterOnce() {
        List<Raci> rows = List.of(new Raci("TICKET", 1L, 10L, "RESPONSIBLE", 1L),
                new Raci("TICKET", 1L, 10L, "ACCOUNTABLE", 1L),
                new Raci("TICKET", 1L, 11L, "CONSULTED", 1L),
                new Raci("TICKET", 1L, 12L, "RESPONSIBLE", 1L));
        Set<Long> c = NotifyRecipientResolver.candidates(rows, Set.of("RESPONSIBLE", "ACCOUNTABLE"), true, 12L);
        assertThat(c).containsExactly(10L, 12L);
        assertThat(NotifyRecipientResolver.candidates(rows, Set.of("RESPONSIBLE"), false, 99L))
                .containsExactly(10L, 12L);
        assertThat(NotifyRecipientResolver.retainEnabled(c, Set.of(10L))).containsExactly(10L);
    }

    @Test
    void plannerMergesSameUserAndChannelAcrossRules() {
        ChannelSpec inApp1 = new ChannelSpec("IN_APP", 1L, null);
        ChannelSpec inApp2 = new ChannelSpec("IN_APP", 2L, null);
        ChannelSpec email = new ChannelSpec("EMAIL", 3L, null);
        List<Planned> plan = NotifyPlanner.plan(List.of(
                new RuleSpec(100L, Set.of(1L, 2L), List.of(inApp1)),
                new RuleSpec(101L, Set.of(2L), List.of(inApp2, email))));
        assertThat(plan).extracting(Planned::ruleId, Planned::userId, Planned::channelType)
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple(100L, 1L, "IN_APP"),
                        org.assertj.core.groups.Tuple.tuple(100L, 2L, "IN_APP"),
                        org.assertj.core.groups.Tuple.tuple(101L, 2L, "EMAIL"));
    }

    @Test
    void plannerSkipsEmptyRecipientsButKeepsWebhook() {
        ChannelSpec hook = new ChannelSpec("WEBHOOK", 4L, "https://h/x");
        List<Planned> plan = NotifyPlanner.plan(List.of(
                new RuleSpec(1L, Set.of(), List.of(new ChannelSpec("EMAIL", 3L, null), hook))));
        assertThat(plan).hasSize(1);
        assertThat(plan.get(0).channelType()).isEqualTo("WEBHOOK");
        assertThat(plan.get(0).userId()).isNull();
    }

    @Test
    void rendererReplacesAllowedOnlyAndEscapesJsonForWebhook() {
        Map<String, String> v = Map.of("OBJECT_TITLE", "a\"b", "TO_STATUS", "DONE");
        assertThat(NotifyTemplateRenderer.render("{OBJECT_TITLE}->{TO_STATUS} {X} {STORY_VERSION}!", v, false))
                .isEqualTo("a\"b->DONE {X} !");
        assertThat(NotifyTemplateRenderer.render("{\"t\":\"{OBJECT_TITLE}\"}", v, true))
                .isEqualTo("{\"t\":\"a\\\"b\"}");
        assertThat(NotifyTemplateRenderer.render("{OBJECT_TITLE}", Map.of("OBJECT_TITLE", "$1\\"), false))
                .isEqualTo("$1\\");
    }

    @Test
    void retryStateMachineFailsAfterMaxRetries() {
        State s = State.initial();
        s = NotifyRetryStateMachine.onFailure(s, 2, "e1");
        assertThat(s.status()).isEqualTo("PENDING");
        assertThat(s.retryCount()).isEqualTo(1);
        s = NotifyRetryStateMachine.onFailure(s, 2, "e2");
        assertThat(s.status()).isEqualTo("PENDING");
        assertThat(s.retryCount()).isEqualTo(2);
        s = NotifyRetryStateMachine.onFailure(s, 2, "e3");
        assertThat(s.status()).isEqualTo("FAILED");
        assertThat(s.errorMsg()).isEqualTo("e3");
        assertThat(NotifyRetryStateMachine.onSuccess(s)).isEqualTo(s);
        assertThat(NotifyRetryStateMachine.onFailure(State.initial(), 0, "x").status()).isEqualTo("FAILED");
        assertThat(NotifyRetryStateMachine.onSuccess(State.initial()).status()).isEqualTo("SENT");
    }

    @Test
    void markReadKeepsFirstReadTime() {
        NotifyRecord r = new NotifyRecord(1L, 2L, "IN_APP", "STORY", 3L, "CREATE", "s", "b");
        LocalDateTime first = LocalDateTime.of(2025, 1, 1, 10, 0);
        assertThat(r.markRead(first)).isTrue();
        assertThat(r.markRead(first.plusHours(1))).isFalse();
        assertThat(r.getNotifyRecordReadTime()).isEqualTo(first);
        assertThat(r.getNotifyRecordStatus()).isEqualTo("READ");
    }

    @Test
    void signerProducesKnownHmac() {
        // RFC 4231 style check: HMAC-SHA256("key", "The quick brown fox jumps over the lazy dog")
        assertThat(WebhookSigner.sign("key", "The quick brown fox jumps over the lazy dog"))
                .isEqualTo("sha256=f7bc83f430538424b13298e6aa6fb143ef4d59a14946175997479dbc2d1a3cd8");
    }
}
