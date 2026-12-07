package com.taskwise.repo;

import com.taskwise.domain.RolePermission;
import java.util.List;
import java.util.Optional;

public interface RolePermissionRepository extends BaseRepository<RolePermission, Long> {
    List<RolePermission> findByRoleId(Long roleId);

    Optional<RolePermission> findByRoleIdAndRolePermissionCode(Long roleId, String rolePermissionCode);
}
