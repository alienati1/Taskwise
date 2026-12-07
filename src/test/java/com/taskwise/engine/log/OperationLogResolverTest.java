package com.taskwise.engine.log;

import static org.assertj.core.api.Assertions.assertThat;

import com.taskwise.domain.OperationType;
import java.util.Map;
import org.junit.jupiter.api.Test;

class OperationLogResolverTest {

    @Test
    void declaredTypeWins() {
        assertThat(OperationLogResolver.resolveType(OperationType.EXPORT, "GET", "/api/x"))
                .isEqualTo(OperationType.EXPORT);
    }

    @Test
    void httpMethodMapping() {
        assertThat(OperationLogResolver.resolveType(null, "GET", "/api/projects")).isEqualTo(OperationType.QUERY);
        assertThat(OperationLogResolver.resolveType(null, "GET", "/api/projects/{id}"))
                .isEqualTo(OperationType.VIEW);
        assertThat(OperationLogResolver.resolveType(null, "POST", "/api/projects")).isEqualTo(OperationType.CREATE);
        assertThat(OperationLogResolver.resolveType(null, "PUT", "/api/projects/{id}"))
                .isEqualTo(OperationType.UPDATE);
        assertThat(OperationLogResolver.resolveType(null, "PATCH", "/api/projects/{id}"))
                .isEqualTo(OperationType.UPDATE);
        assertThat(OperationLogResolver.resolveType(null, "DELETE", "/api/projects/{id}"))
                .isEqualTo(OperationType.DELETE);
        assertThat(OperationLogResolver.resolveType(null, null, null)).isEqualTo(OperationType.QUERY);
    }

    @Test
    void loginAndLogoutRoutes() {
        assertThat(OperationLogResolver.resolveType(null, "POST", "/api/auth/login")).isEqualTo(OperationType.LOGIN);
        assertThat(OperationLogResolver.resolveType(null, "POST", "/api/auth/logout"))
                .isEqualTo(OperationType.LOGOUT);
    }

    @Test
    void pathVariableResolution() {
        assertThat(OperationLogResolver.resolveObjectId(Map.of("projectId", "7", "id", "9"))).isEqualTo(9L);
        assertThat(OperationLogResolver.resolveObjectId(Map.of("projectId", "7"))).isNull();
        assertThat(OperationLogResolver.resolveObjectId(Map.of("userId", "3"))).isEqualTo(3L);
        assertThat(OperationLogResolver.resolveObjectId(Map.of("id", "abc"))).isNull();
        assertThat(OperationLogResolver.resolveProjectId(Map.of("projectId", "7"))).isEqualTo(7L);
        assertThat(OperationLogResolver.resolveOrgId(Map.of())).isNull();
        assertThat(OperationLogResolver.resolveObjectId(null)).isNull();
    }

    @Test
    void controllerNameStripsSuffix() {
        class ProjectMemberController {
        }
        assertThat(OperationLogResolver.controllerName(ProjectMemberController.class)).isEqualTo("ProjectMember");
    }
}
