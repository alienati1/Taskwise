package com.taskwise.api;

import com.taskwise.domain.ProjectRole;
import com.taskwise.domain.RolePermission;
import com.taskwise.security.OperatorContext;
import com.taskwise.service.admin.ProjectRoleService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/project-roles")
public class ProjectRoleController {

    public record CreateRoleRequest(@NotNull Long orgId, @NotBlank @Size(max = 100) String roleName) {
    }

    public record UpdateRoleRequest(@NotBlank @Size(max = 100) String roleName, @NotNull Long rowVersion) {
    }

    public record PermissionRequest(@NotBlank String rolePermissionCode) {
    }

    public record RoleResponse(Long roleId, String roleName, Long orgId, Long rowVersion) {
        static RoleResponse of(ProjectRole r) {
            return new RoleResponse(r.getRoleId(), r.getRoleName(), r.getOrgId(), r.getRowVersion());
        }
    }

    public record PermissionResponse(Long rolePermissionId, Long roleId, String rolePermissionCode) {
        static PermissionResponse of(RolePermission p) {
            return new PermissionResponse(p.getRolePermissionId(), p.getRoleId(), p.getRolePermissionCode());
        }
    }

    private final ProjectRoleService service;

    public ProjectRoleController(ProjectRoleService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RoleResponse create(@Valid @RequestBody CreateRoleRequest request) {
        return RoleResponse.of(service.create(OperatorContext.current(), request.orgId(), request.roleName()));
    }

    @PutMapping("/{roleId}")
    public RoleResponse update(@PathVariable Long roleId, @Valid @RequestBody UpdateRoleRequest request) {
        return RoleResponse.of(service.rename(OperatorContext.current(), roleId,
                request.roleName(), request.rowVersion()));
    }

    @DeleteMapping("/{roleId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long roleId) {
        service.delete(OperatorContext.current(), roleId);
    }

    @GetMapping("/{roleId}")
    public RoleResponse get(@PathVariable Long roleId) {
        return RoleResponse.of(service.get(roleId));
    }

    @GetMapping
    public List<RoleResponse> list(@RequestParam(required = false) Long orgId) {
        return service.list(orgId).stream().map(RoleResponse::of).toList();
    }

    @PostMapping("/{roleId}/permissions")
    @ResponseStatus(HttpStatus.CREATED)
    public PermissionResponse addPermission(@PathVariable Long roleId,
            @Valid @RequestBody PermissionRequest request) {
        return PermissionResponse.of(
                service.addPermission(OperatorContext.current(), roleId, request.rolePermissionCode()));
    }

    @DeleteMapping("/{roleId}/permissions/{code}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removePermission(@PathVariable Long roleId, @PathVariable String code) {
        service.removePermission(OperatorContext.current(), roleId, code);
    }

    @GetMapping("/{roleId}/permissions")
    public List<PermissionResponse> listPermissions(@PathVariable Long roleId) {
        return service.listPermissions(roleId).stream().map(PermissionResponse::of).toList();
    }
}
