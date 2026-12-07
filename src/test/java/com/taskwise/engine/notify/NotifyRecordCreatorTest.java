package com.taskwise.engine.notify;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.taskwise.domain.NotifyRecord;
import com.taskwise.domain.NotifyRule;
import com.taskwise.domain.NotifyRuleChannel;
import com.taskwise.domain.NotifyRuleEvent;
import com.taskwise.domain.NotifyRuleObject;
import com.taskwise.domain.NotifyRuleRole;
import com.taskwise.domain.NotifyTemplate;
import com.taskwise.domain.Raci;
import com.taskwise.domain.User;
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
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

class NotifyRecordCreatorTest {

    private final NotifyRuleRepository rules = mock(NotifyRuleRepository.class);
    private final NotifyRuleObjectRepository objects = mock(NotifyRuleObjectRepository.class);
    private final NotifyRuleEventRepository events = mock(NotifyRuleEventRepository.class);
    private final NotifyRuleRoleRepository roles = mock(NotifyRuleRoleRepository.class);
    private final NotifyRuleChannelRepository channels = mock(NotifyRuleChannelRepository.class);
    private final NotifyTemplateRepository templates = mock(NotifyTemplateRepository.class);
    private final RaciRepository raci = mock(RaciRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final NotifyRecordRepository records = mock(NotifyRecordRepository.class);
    private final List<NotifyRecord> saved = new ArrayList<>();
    private NotifyRecordCreator creator;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(Instant.parse("2025-01-01T00:00:00Z"), ZoneOffset.UTC);
        creator = new NotifyRecordCreator(rules, objects, events, roles, channels, templates, raci, users,
                records, clock, "");
        when(records.save(any(NotifyRecord.class))).thenAnswer(inv -> {
            NotifyRecord r = inv.getArgument(0);
            ReflectionTestUtils.setField(r, "notifyRecordId", (long) (saved.size() + 1));
            saved.add(r);
            return r;
        });
        when(users.findById(any())).thenReturn(Optional.empty());
    }

    private static <T> T withId(T entity, String field, Long id) {
        ReflectionTestUtils.setField(entity, field, id);
        return entity;
    }

    private User user(long id, boolean enabled) {
        User u = new User("INTERNAL", "u" + id, "x", null);
        u.setUserEnabledFlag(enabled);
        return withId(u, "userId", id);
    }

    private void stubRule(String objectType, boolean requester, List<NotifyRuleChannel> chs, List<Raci> rows) {
        NotifyRule rule = withId(new NotifyRule(1L, "r", requester, true), "notifyRuleId", 50L);
        when(rules.findByProjectIdOrderByNotifyRuleIdAsc(1L)).thenReturn(List.of(rule));
        when(objects.findByNotifyRuleId(50L)).thenReturn(List.of(new NotifyRuleObject(50L, objectType)));
        when(events.findByNotifyRuleId(50L)).thenReturn(List.of(new NotifyRuleEvent(50L, "STATUS_CHANGE", "")));
        when(roles.findByNotifyRuleId(50L)).thenReturn(List.of(new NotifyRuleRole(50L, "RESPONSIBLE")));
        when(channels.findByNotifyRuleId(50L)).thenReturn(chs);
        when(raci.findByObjectTypeAndObjectId(objectType, 5L)).thenReturn(rows);
        when(templates.findById(10L)).thenReturn(Optional.of(
                new NotifyTemplate(1L, "in", "IN_APP", "S {OBJECT_ID}", "to {TO_STATUS}")));
        when(templates.findById(11L)).thenReturn(Optional.of(
                new NotifyTemplate(1L, "wh", "WEBHOOK", null, "{\"to\":\"{TO_STATUS}\"}")));
    }

    private NotifyDomainEvent event(String objectType, Long requesterId) {
        return new NotifyDomainEvent("STATUS_CHANGE", objectType, 5L, 1L, "TODO", "DONE", 9L, null, null, "t",
                requesterId);
    }

    @Test
    void createsRecordsForEnabledRecipientsAndSnapshotsRenderedText() {
        stubRule("STORY", false, List.of(
                new NotifyRuleChannel(50L, "IN_APP", 10L, null, null),
                new NotifyRuleChannel(50L, "WEBHOOK", 11L, "https://h/x", null)),
                List.of(new Raci("STORY", 5L, 1L, "RESPONSIBLE", 1L), new Raci("STORY", 5L, 1L, "RESPONSIBLE", 1L),
                        new Raci("STORY", 5L, 2L, "RESPONSIBLE", 1L), new Raci("STORY", 5L, 3L, "RESPONSIBLE", 1L),
                        new Raci("STORY", 5L, 4L, "ACCOUNTABLE", 1L)));
        when(users.findAllById(any())).thenReturn(List.of(user(1, true), user(2, true), user(3, false)));

        List<Long> ids = creator.createRecords(event("STORY", null));

        assertThat(ids).hasSize(3);
        assertThat(saved).extracting(NotifyRecord::getUserId, NotifyRecord::getNotifyChannelType)
                .containsExactlyInAnyOrder(org.assertj.core.groups.Tuple.tuple(1L, "IN_APP"),
                        org.assertj.core.groups.Tuple.tuple(2L, "IN_APP"),
                        org.assertj.core.groups.Tuple.tuple(null, "WEBHOOK"));
        NotifyRecord inApp = saved.stream().filter(r -> "IN_APP".equals(r.getNotifyChannelType())).findFirst()
                .orElseThrow();
        assertThat(inApp.getNotifyRecordSubject()).isEqualTo("S 5");
        assertThat(inApp.getNotifyRecordBody()).isEqualTo("to DONE");
        NotifyRecord hook = saved.stream().filter(r -> "WEBHOOK".equals(r.getNotifyChannelType())).findFirst()
                .orElseThrow();
        assertThat(hook.getNotifyRecordSubject()).isNull();
        assertThat(hook.getNotifyRecordBody()).isEqualTo("{\"to\":\"DONE\"}");
        assertThat(inApp.getNotifyRecordStatus()).isEqualTo("PENDING");
    }

    @Test
    void noRecordWhenAllRecipientsDisabledOrAbsent() {
        stubRule("STORY", false, List.of(new NotifyRuleChannel(50L, "IN_APP", 10L, null, null)),
                List.of(new Raci("STORY", 5L, 3L, "RESPONSIBLE", 1L)));
        when(users.findAllById(any())).thenReturn(List.of(user(3, false)));

        assertThat(creator.createRecords(event("STORY", null))).isEmpty();
        assertThat(saved).isEmpty();
    }

    @Test
    void requesterAddedOnceWhenAlsoInRaci() {
        stubRule("TICKET", true, List.of(new NotifyRuleChannel(50L, "IN_APP", 10L, null, null)),
                List.of(new Raci("TICKET", 5L, 7L, "RESPONSIBLE", 1L)));
        when(users.findAllById(any())).thenReturn(List.of(user(7, true), user(8, true)));

        creator.createRecords(event("TICKET", 7L));
        assertThat(saved).extracting(NotifyRecord::getUserId).containsExactly(7L);

        saved.clear();
        creator.createRecords(event("TICKET", 8L));
        assertThat(saved).extracting(NotifyRecord::getUserId).containsExactlyInAnyOrder(7L, 8L);
    }

    @Test
    void nonMatchingEventCreatesNothing() {
        stubRule("STORY", false, List.of(new NotifyRuleChannel(50L, "IN_APP", 10L, null, null)),
                List.of(new Raci("STORY", 5L, 1L, "RESPONSIBLE", 1L)));
        NotifyDomainEvent note = new NotifyDomainEvent("NOTE", "STORY", 5L, 1L, null, null, 9L, "n", null, "t",
                null);
        assertThat(creator.createRecords(note)).isEmpty();
        ArgumentCaptor<NotifyRecord> none = ArgumentCaptor.forClass(NotifyRecord.class);
        verify(records, org.mockito.Mockito.never()).save(none.capture());
    }
}
