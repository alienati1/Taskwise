package com.taskwise.service.config;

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
import com.taskwise.domain.Status;
import com.taskwise.domain.StatusTransition;
import com.taskwise.repo.ProjectRepository;
import com.taskwise.repo.ProjectRoleRepository;
import com.taskwise.repo.StatusRepository;
import com.taskwise.repo.StatusTransitionRepository;
import com.taskwise.repo.StatusTransitionRoleRepository;
import com.taskwise.repo.StatusTransitionRuleRepository;
import com.taskwise.security.Operator;
import com.taskwise.security.PermissionChecker;
import com.taskwise.security.PermissionCode;
import com.taskwise.security.PermissionDataSource;
import com.taskwise.service.config.StatusTransitionService.TransitionDraft;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class StatusTransitionServiceTest {

    private static final Operator CONFIG = new Operator(1L);
    private static final Operator OTHER = new Operator(2L);
    private static final long PROJECT = 10L;

    private final StatusTransitionRepository transitions = mock(StatusTransitionRepository.class);
    private final StatusTransitionRoleRepository roles = mock(StatusTransitionRoleRepository.class);
    private final StatusTransitionRuleRepository rules = mock(StatusTransitionRuleRepository.class);
    private final StatusRepository statuses = mock(StatusRepository.class);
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
    private final StatusTransitionService service = new StatusTransitionService(transitions, roles, rules,
            statuses, mock(ProjectRepository.class), mock(ProjectRoleRepository.class), permissions);

    private List<StatusTransition> stored;

    private static Status status(long id, String name, boolean initial) {
        Status s = new Status(PROJECT, "STORY", name, name, "IN_PROGRESS", initial, 0);
        ReflectionTestUtils.setField(s, "statusId", id);
        return s;
    }

    @BeforeEach
    void setUp() {
        stored = new ArrayList<>();
        when(statuses.findByProjectIdAndStatusObjectTypeOrderByStatusSortNoAscStatusIdAsc(PROJECT, "STORY"))
                .thenReturn(List.of(status(1, "待办", true), status(2, "进行中", false), status(3, "完成", false)));
        when(transitions.findByProjectIdAndStatusObjectTypeOrderByStatusTransitionIdAsc(PROJECT, "STORY"))
                .thenAnswer(i -> new ArrayList<>(stored));
        when(transitions.saveAndFlush(any(StatusTransition.class))).thenAnswer(i -> i.getArgument(0));
    }

    @Test
    void createRejectsSelfLoop() {
        assertThatThrownBy(() -> service.create(CONFIG, PROJECT, "STORY", 2L, 2L, null))
                .isInstanceOf(ValidationFailedException.class);
        verify(transitions, never()).saveAndFlush(any());
    }

    @Test
    void createRejectsEndpointOutsideProjectAndType() {
        assertThatThrownBy(() -> service.create(CONFIG, PROJECT, "STORY", 1L, 99L, null))
                .isInstanceOf(ValidationFailedException.class);
        verify(transitions, never()).saveAndFlush(any());
    }

    @Test
    void createRejectsDuplicatePath() {
        when(transitions.findByProjectIdAndStatusObjectTypeAndFromStatusIdAndToStatusId(PROJECT, "STORY", 1L, 2L))
                .thenReturn(Optional.of(new StatusTransition(PROJECT, "STORY", 1L, 2L, null)));
        assertThatThrownBy(() -> service.create(CONFIG, PROJECT, "STORY", 1L, 2L, null))
                .isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void createRejectsNonCustomizableType() {
        assertThatThrownBy(() -> service.create(CONFIG, PROJECT, "TASK", 1L, 2L, null))
                .isInstanceOf(ValidationFailedException.class);
    }

    @Test
    void createRequiresProjectConfig() {
        assertThatThrownBy(() -> service.create(OTHER, PROJECT, "STORY", 1L, 2L, null))
                .isInstanceOf(PermissionDeniedException.class);
        verify(transitions, never()).saveAndFlush(any());
    }

    @Test
    void saveConfigurationListsStatusesWithoutInboundEdge() {
        List<TransitionDraft> drafts = List.of(new TransitionDraft(1L, 2L, null));
        assertThatThrownBy(() -> service.saveConfiguration(CONFIG, PROJECT, "STORY", drafts))
                .isInstanceOf(ValidationFailedException.class)
                .hasMessageContaining("完成")
                .hasMessageNotContaining("进行中");
        verify(transitions, never()).saveAndFlush(any());
    }

    @Test
    void saveConfigurationSavesWhenEveryNonInitialStatusHasInboundEdge() {
        List<TransitionDraft> drafts = List.of(new TransitionDraft(1L, 2L, "开始"), new TransitionDraft(2L, 3L, null));
        List<StatusTransition> result = service.saveConfiguration(CONFIG, PROJECT, "STORY", drafts);
        assertThat(result).hasSize(2);
    }

    @Test
    void saveConfigurationRejectsDuplicateDraft() {
        List<TransitionDraft> drafts = List.of(new TransitionDraft(1L, 2L, null), new TransitionDraft(1L, 2L, null));
        assertThatThrownBy(() -> service.saveConfiguration(CONFIG, PROJECT, "STORY", drafts))
                .isInstanceOf(DuplicateKeyException.class);
    }
}
