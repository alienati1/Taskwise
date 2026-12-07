package com.taskwise.api;

import com.taskwise.domain.ProjectMember;
import com.taskwise.security.OperatorContext;
import com.taskwise.service.admin.ProjectMemberService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/projects/{projectId}/members")
public class ProjectMemberController {

    public record GrantRequest(@NotNull Long userId, @NotNull Long roleId) {
    }

    public record ChangeRoleRequest(@NotNull Long roleId, @NotNull Long rowVersion) {
    }

    public record MemberResponse(Long projectMemberId, Long projectId, Long userId, Long roleId, Long rowVersion) {
        static MemberResponse of(ProjectMember m) {
            return new MemberResponse(m.getProjectMemberId(), m.getProjectId(), m.getUserId(),
                    m.getRoleId(), m.getRowVersion());
        }
    }

    private final ProjectMemberService service;

    public ProjectMemberController(ProjectMemberService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public MemberResponse grant(@PathVariable Long projectId, @Valid @RequestBody GrantRequest request) {
        return MemberResponse.of(service.grant(OperatorContext.current(), projectId,
                request.userId(), request.roleId()));
    }

    @PutMapping("/{userId}")
    public MemberResponse changeRole(@PathVariable Long projectId, @PathVariable Long userId,
            @Valid @RequestBody ChangeRoleRequest request) {
        return MemberResponse.of(service.changeRole(OperatorContext.current(), projectId, userId,
                request.roleId(), request.rowVersion()));
    }

    @GetMapping
    public List<MemberResponse> list(@PathVariable Long projectId) {
        return service.list(projectId).stream().map(MemberResponse::of).toList();
    }
}
