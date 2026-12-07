package com.taskwise.service.raci;

import com.taskwise.domain.DomainObjectType;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 直接用原生 SQL 查询 V2/V3 业务表。表名、列名均来自固定白名单,不拼入外部输入。
 */
@Component
public class JdbcRaciObjectLookup implements RaciObjectLookup {

    /** 对象类型 -> 主键列(表名与类型码一致)。 */
    private static final Map<DomainObjectType, String> ID_COLUMNS = Map.of(
            DomainObjectType.TICKET, "TICKET_ID",
            DomainObjectType.REQUIREMENT, "REQUIREMENT_ID",
            DomainObjectType.STORY, "STORY_ID",
            DomainObjectType.TASK, "TASK_ID",
            DomainObjectType.BUG, "BUG_ID");

    private static final List<DomainObjectType> STATUS_TABLE_TYPES = List.of(
            DomainObjectType.TICKET, DomainObjectType.REQUIREMENT,
            DomainObjectType.STORY, DomainObjectType.BUG);

    private final JdbcTemplate jdbc;

    public JdbcRaciObjectLookup(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<Long> projectIdOf(DomainObjectType type, Long objectId) {
        String idColumn = ID_COLUMNS.get(type);
        if (idColumn == null || objectId == null) {
            return Optional.empty();
        }
        String sql = "SELECT PROJECT_ID FROM " + type.name() + " WHERE " + idColumn
                + " = ? AND DELETED_FLAG = false";
        return jdbc.queryForList(sql, Long.class, objectId).stream().findFirst();
    }

    @Override
    public List<UnfinishedAssignment> findUnfinishedAssignments(Long projectId, Long userId) {
        List<UnfinishedAssignment> result = new java.util.ArrayList<>();
        for (DomainObjectType type : STATUS_TABLE_TYPES) {
            String sql = "SELECT r.RACI_OBJECT_ID, r.RACI_ROLE FROM RACI r"
                    + " JOIN " + type.name() + " o ON o." + ID_COLUMNS.get(type) + " = r.RACI_OBJECT_ID"
                    + " JOIN STATUS s ON s.STATUS_ID = o.STATUS_ID"
                    + " WHERE r.RACI_OBJECT_TYPE = '" + type.name() + "'"
                    + " AND r.DELETED_FLAG = false AND o.DELETED_FLAG = false"
                    + " AND r.USER_ID = ? AND r.PROJECT_ID = ?"
                    + " AND r.RACI_ROLE IN ('RESPONSIBLE', 'ACCOUNTABLE')"
                    + " AND s.STATUS_CATEGORY <> 'DONE'"
                    + " ORDER BY r.RACI_OBJECT_ID, r.RACI_ROLE";
            collect(result, type, sql, userId, projectId);
        }
        String taskSql = "SELECT r.RACI_OBJECT_ID, r.RACI_ROLE FROM RACI r"
                + " JOIN TASK o ON o.TASK_ID = r.RACI_OBJECT_ID"
                + " WHERE r.RACI_OBJECT_TYPE = 'TASK'"
                + " AND r.DELETED_FLAG = false AND o.DELETED_FLAG = false"
                + " AND r.USER_ID = ? AND r.PROJECT_ID = ?"
                + " AND r.RACI_ROLE IN ('RESPONSIBLE', 'ACCOUNTABLE')"
                + " AND o.TASK_STATUS NOT IN ('DONE', 'CANCELLED')"
                + " ORDER BY r.RACI_OBJECT_ID, r.RACI_ROLE";
        collect(result, DomainObjectType.TASK, taskSql, userId, projectId);
        return result;
    }

    private void collect(List<UnfinishedAssignment> out, DomainObjectType type, String sql,
            Long userId, Long projectId) {
        jdbc.query(sql, rs -> {
            out.add(new UnfinishedAssignment(type.name(), rs.getLong(1), rs.getString(2)));
        }, userId, projectId);
    }
}
