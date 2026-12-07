package com.taskwise.engine.status;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.taskwise.common.exception.InvalidTransitionException;
import com.taskwise.common.exception.PermissionDeniedException;
import com.taskwise.common.exception.StatusTransitionFailedException;
import com.taskwise.common.exception.TransitionRuleViolationException;
import com.taskwise.common.exception.ValidationFailedException;
import com.taskwise.domain.DomainObjectType;
import com.taskwise.domain.ProjectMember;
import com.taskwise.domain.Raci;
import com.taskwise.domain.Status;
import com.taskwise.domain.StatusLog;
import com.taskwise.domain.StatusTransition;
import com.taskwise.domain.StatusTransitionRole;
import com.taskwise.domain.StatusTransitionRule;
import com.taskwise.repo.ProjectMemberRepository;
import com.taskwise.repo.RaciRepository;
import com.taskwise.repo.StatusLogRepository;
import com.taskwise.repo.StatusRepository;
import com.taskwise.repo.StatusTransitionRepository;
import com.taskwise.repo.StatusTransitionRoleRepository;
import com.taskwise.repo.StatusTransitionRuleRepository;
import com.taskwise.security.Operator;
import com.taskwise.security.PermissionChecker;
import com.taskwise.security.PermissionCode;
import com.taskwise.security.PermissionDataSource;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Transactional;

class DefaultStatusEngineTest {

    private static final long PROJECT = 10L;
    private static final long OBJ = 100L;
    private static final Operator EDITOR = new Operator(1L);
    private static final Operator VIEWER = new Operator(2L);
    private static final Instant NOW_INSTANT = Instant.parse("2024-05-06T07:08:09Z");
    private static final LocalDateTime NOW = LocalDateTime.ofInstant(NOW_INSTANT, ZoneOffset.UTC);
    private static final LocalDateTime EARLIER = LocalDateTime.of(2020, 1, 2, 3, 4, 5);
    private static final ObjectMapper MAPPER = new ObjectMapper();

    // 状态 ID
    private static final long S_IN_PROGRESS = 1, S_IN_TEST = 2, S_ACCEPTED = 3, S_CLOSED = 4;
    private static final long B_NEW = 11, B_CLOSED = 12, B_REOPENED = 13;
    private static final long R_COMPLETED = 21, R_IN_PROGRESS = 22, R_CLOSED = 23;

    private final StatusRepository statusRepo = mock(StatusRepository.class);
    private final StatusTransitionRepository transitionRepo = mock(StatusTransitionRepository.class);
    private final StatusTransitionRuleRepository ruleRepo = mock(StatusTransitionRuleRepository.class);
    private final StatusTransitionRoleRepository roleRepo = mock(StatusTransitionRoleRepository.class);
    private final RaciRepository raciRepo = mock(RaciRepository.class);
    private final ProjectMemberRepository memberRepo = mock(ProjectMemberRepository.class);
    private final StatusLogRepository logRepo = mock(StatusLogRepository.class);
    private final ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);
    private final FakeSubjects subjects = new FakeSubjects();
    private final Clock clock = Clock.fixed(NOW_INSTANT, ZoneOffset.UTC);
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
            return userId == 1L ? Set.of(PermissionCode.PROJECT_EDIT, PermissionCode.PROJECT_VIEW)
                    : Set.of(PermissionCode.PROJECT_VIEW);
        }
    });
    private DefaultStatusEngine engine;

    private final Map<Long, Status> statusById = new HashMap<>();
    private final Map<String, StatusTransition> transitionByKey = new HashMap<>();
    private final Map<Long, List<StatusTransitionRule>> rulesByTransition = new HashMap<>();
    private long nextTransitionId = 1000;

    /** 内存版业务对象访问。 */
    static class FakeSubjects implements StatusSubjectAccess {
        SubjectState state;
        Map<String, Object> fields = new HashMap<>();
        long unfinishedChildren;
        long openBugs;
        RuntimeException failOnUpdate;
        String reasonColumn = "BUG_CLOSE_REASON";
        int updates;

        @Override
        public Optional<SubjectState> load(DomainObjectType type, long objectId) {
            return Optional.ofNullable(state);
        }

        @Override
        public String closeReasonColumn(DomainObjectType type) {
            return type == DomainObjectType.STORY ? "STORY_CLOSE_REASON" : reasonColumn;
        }

        @Override
        public Object fieldValue(DomainObjectType type, long objectId, String field) {
            return fields.get(field);
        }

        @Override
        public void updateStatus(DomainObjectType type, long objectId, long expectedStatusId, long toStatusId,
                LocalDateTime closeTime, String closeReason, long operatorId, LocalDateTime now) {
            if (failOnUpdate != null) {
                throw failOnUpdate;
            }
            updates++;
            state = new SubjectState(state.projectId(), toStatusId, closeTime, closeReason);
        }

        @Override
        public long countUnfinishedChildren(DomainObjectType type, long objectId) {
            return unfinishedChildren;
        }

        @Override
        public long countOpenBugs(long storyId) {
            return openBugs;
        }
    }

    private Status status(long id, DomainObjectType type, String code, String category) {
        Status s = new Status(PROJECT, type.name(), code, code, category, false, (int) id);
        ReflectionTestUtils.setField(s, "statusId", id);
        statusById.put(id, s);
        return s;
    }

    private StatusTransition transition(long from, long to) {
        Status f = statusById.get(from);
        StatusTransition t = new StatusTransition(PROJECT, f.getStatusObjectType(), from, to, null);
        ReflectionTestUtils.setField(t, "statusTransitionId", nextTransitionId++);
        transitionByKey.put(from + ">" + to, t);
        return t;
    }

    private StatusTransitionRule rule(StatusTransition t, String type, String fieldParam, String msg) {
        JsonNode param = fieldParam == null ? null : MAPPER.createObjectNode().put("field", fieldParam);
        StatusTransitionRule r = new StatusTransitionRule(t.getStatusTransitionId(), type, param, msg, true);
        ReflectionTestUtils.setField(r, "statusTransitionRuleId", (long) (rulesByTransition.size() * 10
                + rulesByTransition.getOrDefault(t.getStatusTransitionId(), List.of()).size() + 1));
        rulesByTransition.computeIfAbsent(t.getStatusTransitionId(), k -> new ArrayList<>()).add(r);
        return r;
    }

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        status(S_IN_PROGRESS, DomainObjectType.STORY, "IN_PROGRESS", "IN_PROGRESS");
        status(S_IN_TEST, DomainObjectType.STORY, "IN_TEST", "IN_PROGRESS");
        status(S_ACCEPTED, DomainObjectType.STORY, "ACCEPTED", "DONE");
        status(S_CLOSED, DomainObjectType.STORY, "CLOSED", "DONE");
        status(B_NEW, DomainObjectType.BUG, "NEW", "NOT_STARTED");
        status(B_CLOSED, DomainObjectType.BUG, "CLOSED", "DONE");
        status(B_REOPENED, DomainObjectType.BUG, "REOPENED", "IN_PROGRESS");
        status(R_COMPLETED, DomainObjectType.REQUIREMENT, "COMPLETED", "IN_PROGRESS");
        status(R_IN_PROGRESS, DomainObjectType.REQUIREMENT, "IN_PROGRESS", "IN_PROGRESS");
        status(R_CLOSED, DomainObjectType.REQUIREMENT, "CLOSED", "DONE");

        when(statusRepo.findById(anyLong())).thenAnswer(i -> Optional.ofNullable(statusById.get(i.getArgument(0))));
        when(statusRepo.findByProjectIdAndStatusObjectTypeAndStatusCode(anyLong(), anyString(), anyString()))
                .thenAnswer(i -> statusById.values().stream()
                        .filter(s -> s.getProjectId().equals(i.getArgument(0))
                                && s.getStatusObjectType().equals(i.getArgument(1))
                                && s.getStatusCode().equals(i.getArgument(2)))
                        .findFirst());
        when(transitionRepo.findByProjectIdAndStatusObjectTypeAndFromStatusIdAndToStatusId(anyLong(), anyString(),
                anyLong(), anyLong()))
                .thenAnswer(i -> Optional.ofNullable(transitionByKey.get(i.getArgument(2) + ">" + i.getArgument(3))));
        when(ruleRepo.findByStatusTransitionId(anyLong()))
                .thenAnswer(i -> rulesByTransition.getOrDefault(i.getArgument(0), List.of()));
        when(roleRepo.findByStatusTransitionId(anyLong())).thenReturn(List.of());
        when(raciRepo.findByObjectTypeAndObjectIdAndRole(anyString(), anyLong(), anyString())).thenReturn(List.of());
        when(logRepo.save(any(StatusLog.class))).thenAnswer(i -> i.getArgument(0));
        engine = new DefaultStatusEngine(statusRepo, transitionRepo, ruleRepo, roleRepo, raciRepo, memberRepo,
                permissions, subjects, logRepo, publisher, clock);
    }

    private void storyAt(long statusId, LocalDateTime closeTime, String closeReason) {
        subjects.state = new StatusSubjectAccess.SubjectState(PROJECT, statusId, closeTime, closeReason);
    }

    private TransitionResult run(DomainObjectType type, String to, Operator op, TransitionInput in) {
        return engine.execute(type, OBJ, PROJECT, to, op, in);
    }

    // ---------- 白名单与权限 ----------

    @Test
    void missingTransitionIsRejectedWithoutSideEffects() {
        storyAt(S_IN_PROGRESS, null, null);
        assertThatThrownBy(() -> run(DomainObjectType.STORY, "ACCEPTED", EDITOR, TransitionInput.none()))
                .isInstanceOf(InvalidTransitionException.class);
        assertThat(subjects.state.statusId()).isEqualTo(S_IN_PROGRESS);
        verify(logRepo, never()).save(any());
        verify(publisher, never()).publishEvent(any(Object.class));
    }

    @Test
    void unknownOrDisabledTargetIsRejected() {
        storyAt(S_IN_PROGRESS, null, null);
        assertThatThrownBy(() -> run(DomainObjectType.STORY, "NOPE", EDITOR, TransitionInput.none()))
                .isInstanceOf(InvalidTransitionException.class);
        statusById.get(S_IN_TEST).setStatusEnabledFlag(false);
        transition(S_IN_PROGRESS, S_IN_TEST);
        assertThatThrownBy(() -> run(DomainObjectType.STORY, "IN_TEST", EDITOR, TransitionInput.none()))
                .isInstanceOf(InvalidTransitionException.class);
    }

    @Test
    void operatorWithoutProjectEditIsDenied() {
        transition(S_IN_PROGRESS, S_IN_TEST);
        storyAt(S_IN_PROGRESS, null, null);
        assertThatThrownBy(() -> run(DomainObjectType.STORY, "IN_TEST", VIEWER, TransitionInput.none()))
                .isInstanceOf(PermissionDeniedException.class);
        assertThat(subjects.state.statusId()).isEqualTo(S_IN_PROGRESS);
        verify(logRepo, never()).save(any());
    }

    @Test
    void roleRestrictionRequiresListedProjectRole() {
        StatusTransition t = transition(S_IN_PROGRESS, S_IN_TEST);
        when(roleRepo.findByStatusTransitionId(t.getStatusTransitionId()))
                .thenReturn(List.of(new StatusTransitionRole(t.getStatusTransitionId(), 77L)));
        storyAt(S_IN_PROGRESS, null, null);

        when(memberRepo.findByProjectIdAndUserId(PROJECT, 1L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> run(DomainObjectType.STORY, "IN_TEST", EDITOR, TransitionInput.none()))
                .isInstanceOf(PermissionDeniedException.class).hasMessageContaining("角色不符");

        when(memberRepo.findByProjectIdAndUserId(PROJECT, 1L))
                .thenReturn(Optional.of(new ProjectMember(PROJECT, 1L, 88L)));
        assertThatThrownBy(() -> run(DomainObjectType.STORY, "IN_TEST", EDITOR, TransitionInput.none()))
                .isInstanceOf(PermissionDeniedException.class);

        when(memberRepo.findByProjectIdAndUserId(PROJECT, 1L))
                .thenReturn(Optional.of(new ProjectMember(PROJECT, 1L, 77L)));
        assertThat(run(DomainObjectType.STORY, "IN_TEST", EDITOR, TransitionInput.none()).toCode())
                .isEqualTo("IN_TEST");
    }

    @Test
    void canTransitionChecksWhitelistPermissionAndRole() {
        StatusTransition t = transition(S_IN_PROGRESS, S_IN_TEST);
        assertThat(engine.canTransition(DomainObjectType.STORY, S_IN_PROGRESS, S_IN_TEST, EDITOR)).isTrue();
        assertThat(engine.canTransition(DomainObjectType.STORY, S_IN_PROGRESS, S_IN_TEST, VIEWER)).isFalse();
        assertThat(engine.canTransition(DomainObjectType.STORY, S_IN_TEST, S_IN_PROGRESS, EDITOR)).isFalse();
        assertThat(engine.canTransition(DomainObjectType.BUG, S_IN_PROGRESS, S_IN_TEST, EDITOR)).isFalse();
        when(roleRepo.findByStatusTransitionId(t.getStatusTransitionId()))
                .thenReturn(List.of(new StatusTransitionRole(t.getStatusTransitionId(), 77L)));
        when(memberRepo.findByProjectIdAndUserId(PROJECT, 1L))
                .thenReturn(Optional.of(new ProjectMember(PROJECT, 1L, 88L)));
        assertThat(engine.canTransition(DomainObjectType.STORY, S_IN_PROGRESS, S_IN_TEST, EDITOR)).isFalse();
    }

    // ---------- 流转条件 ----------

    @Test
    void requireFieldUsesRuleMessageOrDefaultNamingCondition() {
        StatusTransition t = transition(S_IN_PROGRESS, S_IN_TEST);
        rule(t, "REQUIRE_FIELD", "STORY_ACCEPTANCE_CRITERIA", "请填写验收标准");
        storyAt(S_IN_PROGRESS, null, null);
        assertThatThrownBy(() -> run(DomainObjectType.STORY, "IN_TEST", EDITOR, TransitionInput.none()))
                .isInstanceOf(TransitionRuleViolationException.class).hasMessage("请填写验收标准");

        rulesByTransition.clear();
        rule(t, "REQUIRE_FIELD", "STORY_ACCEPTANCE_CRITERIA", null);
        assertThatThrownBy(() -> run(DomainObjectType.STORY, "IN_TEST", EDITOR, TransitionInput.none()))
                .isInstanceOf(TransitionRuleViolationException.class)
                .hasMessageContaining("REQUIRE_FIELD").hasMessageContaining("STORY_ACCEPTANCE_CRITERIA");
        assertThat(subjects.state.statusId()).isEqualTo(S_IN_PROGRESS);
        verify(logRepo, never()).save(any());

        subjects.fields.put("STORY_ACCEPTANCE_CRITERIA", "   ");
        assertThatThrownBy(() -> run(DomainObjectType.STORY, "IN_TEST", EDITOR, TransitionInput.none()))
                .isInstanceOf(TransitionRuleViolationException.class);
        subjects.fields.put("STORY_ACCEPTANCE_CRITERIA", "ok");
        run(DomainObjectType.STORY, "IN_TEST", EDITOR, TransitionInput.none());
        assertThat(subjects.state.statusId()).isEqualTo(S_IN_TEST);
    }

    @Test
    void requireFieldOnCloseReasonReadsSubmittedReason() {
        StatusTransition t = transition(S_IN_TEST, S_CLOSED);
        rule(t, "REQUIRE_FIELD", "STORY_CLOSE_REASON", "关闭故事必须填写关闭原因");
        storyAt(S_IN_TEST, null, null);
        assertThatThrownBy(() -> run(DomainObjectType.STORY, "CLOSED", EDITOR, TransitionInput.none()))
                .hasMessage("关闭故事必须填写关闭原因");
        TransitionResult r = run(DomainObjectType.STORY, "CLOSED", EDITOR, TransitionInput.withCloseReason("CANCELLED"));
        assertThat(r.closeReason()).isEqualTo("CANCELLED");
    }

    @Test
    void requireResponsibleAndAccountable() {
        StatusTransition t = transition(S_IN_PROGRESS, S_IN_TEST);
        rule(t, "REQUIRE_RESPONSIBLE", null, null);
        rule(t, "REQUIRE_ACCOUNTABLE", null, "需要 A");
        storyAt(S_IN_PROGRESS, null, null);
        assertThatThrownBy(() -> run(DomainObjectType.STORY, "IN_TEST", EDITOR, TransitionInput.none()))
                .isInstanceOf(TransitionRuleViolationException.class)
                .hasMessageContaining("REQUIRE_RESPONSIBLE").hasMessageContaining("RESPONSIBLE");

        when(raciRepo.findByObjectTypeAndObjectIdAndRole("STORY", OBJ, "RESPONSIBLE"))
                .thenReturn(List.of(new Raci("STORY", OBJ, 5L, "RESPONSIBLE", PROJECT)));
        assertThatThrownBy(() -> run(DomainObjectType.STORY, "IN_TEST", EDITOR, TransitionInput.none()))
                .hasMessage("需要 A");

        when(raciRepo.findByObjectTypeAndObjectIdAndRole("STORY", OBJ, "ACCOUNTABLE"))
                .thenReturn(List.of(new Raci("STORY", OBJ, 6L, "ACCOUNTABLE", PROJECT)));
        run(DomainObjectType.STORY, "IN_TEST", EDITOR, TransitionInput.none());
        assertThat(subjects.state.statusId()).isEqualTo(S_IN_TEST);
    }

    @Test
    void requireChildrenDoneAndNoOpenBug() {
        StatusTransition t = transition(S_IN_PROGRESS, S_IN_TEST);
        rule(t, "REQUIRE_CHILDREN_DONE", null, null);
        rule(t, "REQUIRE_NO_OPEN_BUG", null, null);
        storyAt(S_IN_PROGRESS, null, null);

        subjects.unfinishedChildren = 1;
        assertThatThrownBy(() -> run(DomainObjectType.STORY, "IN_TEST", EDITOR, TransitionInput.none()))
                .hasMessageContaining("REQUIRE_CHILDREN_DONE");
        subjects.unfinishedChildren = 0;
        subjects.openBugs = 2;
        assertThatThrownBy(() -> run(DomainObjectType.STORY, "IN_TEST", EDITOR, TransitionInput.none()))
                .hasMessageContaining("REQUIRE_NO_OPEN_BUG");
        subjects.openBugs = 0; // 没有子对象/缺陷视为满足
        run(DomainObjectType.STORY, "IN_TEST", EDITOR, TransitionInput.none());
        assertThat(subjects.state.statusId()).isEqualTo(S_IN_TEST);
    }

    @Test
    void disabledRulesAreIgnored() {
        StatusTransition t = transition(S_IN_PROGRESS, S_IN_TEST);
        StatusTransitionRule r = rule(t, "REQUIRE_RESPONSIBLE", null, null);
        r.setEnabledFlag(false);
        storyAt(S_IN_PROGRESS, null, null);
        run(DomainObjectType.STORY, "IN_TEST", EDITOR, TransitionInput.none());
        assertThat(subjects.state.statusId()).isEqualTo(S_IN_TEST);
    }

    // ---------- 关闭时间/原因 ----------

    @Test
    void enteringDoneWritesServerTimeAndReasonAndLogs() {
        transition(R_COMPLETED, R_CLOSED);
        subjects.state = new StatusSubjectAccess.SubjectState(PROJECT, R_COMPLETED, null, null);
        TransitionResult r = run(DomainObjectType.REQUIREMENT, "CLOSED", EDITOR,
                new TransitionInput("DONE_OK", "备注"));
        assertThat(r.closeTime()).isEqualTo(NOW);
        assertThat(r.closeReason()).isEqualTo("DONE_OK");
        assertThat(subjects.state.closeTime()).isEqualTo(NOW);

        ArgumentCaptor<StatusLog> log = ArgumentCaptor.forClass(StatusLog.class);
        verify(logRepo).save(log.capture());
        assertThat(log.getValue().getFromCode()).isEqualTo("COMPLETED");
        assertThat(log.getValue().getToCode()).isEqualTo("CLOSED");
        assertThat(log.getValue().getObjectType()).isEqualTo("REQUIREMENT");
        assertThat(log.getValue().getObjectId()).isEqualTo(OBJ);
        assertThat(log.getValue().getProjectId()).isEqualTo(PROJECT);
        assertThat(log.getValue().getRemark()).isEqualTo("备注");

        ArgumentCaptor<Object> ev = ArgumentCaptor.forClass(Object.class);
        verify(publisher).publishEvent(ev.capture());
        assertThat(ev.getValue()).isEqualTo(new StatusChangedEvent("REQUIREMENT", OBJ, PROJECT, "COMPLETED",
                "CLOSED", 1L, NOW));
    }

    @Test
    void doneToDonePreservesCloseFields() {
        transition(S_ACCEPTED, S_CLOSED);
        storyAt(S_ACCEPTED, EARLIER, "COMPLETED");
        TransitionResult r = run(DomainObjectType.STORY, "CLOSED", EDITOR, TransitionInput.withCloseReason("OTHER"));
        assertThat(r.closeTime()).isEqualTo(EARLIER);
        assertThat(r.closeReason()).isEqualTo("COMPLETED");
        assertThat(subjects.state.statusId()).isEqualTo(S_CLOSED);
    }

    @Test
    void enteringDoneWithExistingCloseTimeKeepsIt() {
        transition(R_IN_PROGRESS, R_CLOSED);
        subjects.state = new StatusSubjectAccess.SubjectState(PROJECT, R_IN_PROGRESS, EARLIER, "OLD");
        TransitionResult r = run(DomainObjectType.REQUIREMENT, "CLOSED", EDITOR, TransitionInput.withCloseReason("NEW"));
        assertThat(r.closeTime()).isEqualTo(EARLIER);
        assertThat(r.closeReason()).isEqualTo("OLD");
    }

    @Test
    void leavingDoneClearsCloseFields() {
        transition(B_CLOSED, B_REOPENED);
        subjects.state = new StatusSubjectAccess.SubjectState(PROJECT, B_CLOSED, EARLIER, "fixed");
        TransitionResult r = run(DomainObjectType.BUG, "REOPENED", EDITOR, TransitionInput.none());
        assertThat(r.closeTime()).isNull();
        assertThat(r.closeReason()).isNull();
        assertThat(subjects.state.closeTime()).isNull();
        assertThat(subjects.state.closeReason()).isNull();
    }

    @Test
    void nonDoneToNonDoneLeavesCloseFieldsUntouched() {
        transition(S_IN_PROGRESS, S_IN_TEST);
        storyAt(S_IN_PROGRESS, null, null);
        TransitionResult r = run(DomainObjectType.STORY, "IN_TEST", EDITOR, TransitionInput.withCloseReason("X"));
        assertThat(r.closeTime()).isNull();
        assertThat(r.closeReason()).isNull();
    }

    @Test
    void storyAcceptanceWritesCompletedWithoutRequiringReason() {
        transition(S_IN_TEST, S_ACCEPTED);
        storyAt(S_IN_TEST, null, null);
        TransitionResult r = run(DomainObjectType.STORY, "ACCEPTED", EDITOR, TransitionInput.none());
        assertThat(r.closeReason()).isEqualTo("COMPLETED");
        assertThat(r.closeTime()).isEqualTo(NOW);

        storyAt(S_IN_TEST, null, null);
        r = run(DomainObjectType.STORY, "ACCEPTED", EDITOR, TransitionInput.withCloseReason("IGNORED"));
        assertThat(r.closeReason()).isEqualTo("COMPLETED");
    }

    // ---------- 缺陷关闭原因 ----------

    @Test
    void bugCloseRequiresReasonUpTo255Chars() {
        transition(B_NEW, B_CLOSED);
        subjects.state = new StatusSubjectAccess.SubjectState(PROJECT, B_NEW, null, null);
        assertThatThrownBy(() -> run(DomainObjectType.BUG, "CLOSED", EDITOR, TransitionInput.none()))
                .isInstanceOf(ValidationFailedException.class);
        assertThatThrownBy(() -> run(DomainObjectType.BUG, "CLOSED", EDITOR, TransitionInput.withCloseReason("  ")))
                .isInstanceOf(ValidationFailedException.class);
        assertThatThrownBy(() -> run(DomainObjectType.BUG, "CLOSED", EDITOR,
                TransitionInput.withCloseReason("x".repeat(256)))).isInstanceOf(ValidationFailedException.class);
        assertThat(subjects.state.statusId()).isEqualTo(B_NEW);
        verify(logRepo, never()).save(any());

        TransitionResult r = run(DomainObjectType.BUG, "CLOSED", EDITOR,
                TransitionInput.withCloseReason("x".repeat(255)));
        assertThat(r.closeReason()).hasSize(255);
        assertThat(r.closeTime()).isEqualTo(NOW);
    }

    // ---------- 回滚 ----------

    @Test
    void statusUpdateFailureIsReportedAsTransitionFailureWithNoLogOrEvent() {
        transition(S_IN_PROGRESS, S_IN_TEST);
        storyAt(S_IN_PROGRESS, null, null);
        subjects.failOnUpdate = new IllegalStateException("db down");
        assertThatThrownBy(() -> run(DomainObjectType.STORY, "IN_TEST", EDITOR, TransitionInput.none()))
                .isInstanceOf(StatusTransitionFailedException.class).hasCauseInstanceOf(IllegalStateException.class);
        assertThat(subjects.state.statusId()).isEqualTo(S_IN_PROGRESS);
        verify(logRepo, never()).save(any());
        verify(publisher, never()).publishEvent(any(Object.class));
    }

    @Test
    void logWriteFailureThrowsAndNoEventIsPublished() {
        transition(S_IN_PROGRESS, S_IN_TEST);
        storyAt(S_IN_PROGRESS, null, null);
        when(logRepo.save(any(StatusLog.class))).thenThrow(new IllegalStateException("log failed"));
        assertThatThrownBy(() -> run(DomainObjectType.STORY, "IN_TEST", EDITOR, TransitionInput.none()))
                .isInstanceOf(StatusTransitionFailedException.class);
        verify(publisher, never()).publishEvent(any(Object.class));
    }

    @Test
    void executeRunsInsideATransactionSoFailuresRollBack() throws Exception {
        Transactional tx = DefaultStatusEngine.class
                .getMethod("execute", DomainObjectType.class, long.class, long.class, String.class,
                        Operator.class, TransitionInput.class)
                .getAnnotation(Transactional.class);
        assertThat(tx).isNotNull();
        assertThat(tx.readOnly()).isFalse();
    }

    @Test
    void unsupportedTypeAndForeignProjectAreRejected() {
        assertThatThrownBy(() -> run(DomainObjectType.TASK, "DONE", EDITOR, TransitionInput.none()))
                .isInstanceOf(ValidationFailedException.class);
        subjects.state = new StatusSubjectAccess.SubjectState(99L, S_IN_PROGRESS, null, null);
        assertThatThrownBy(() -> run(DomainObjectType.STORY, "IN_TEST", EDITOR, TransitionInput.none()))
                .isInstanceOf(ValidationFailedException.class);
        verify(logRepo, never()).save(any());
    }
}
