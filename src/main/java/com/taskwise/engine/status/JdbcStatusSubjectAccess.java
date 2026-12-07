package com.taskwise.engine.status;

import com.taskwise.common.exception.OptimisticLockConflictException;
import com.taskwise.common.exception.ValidationFailedException;
import com.taskwise.domain.DomainObjectType;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 基于 V2 业务表的通用实现。表名、列名只取自下面的固定白名单,外部输入只作为绑定参数。
 */
@Component
public class JdbcStatusSubjectAccess implements StatusSubjectAccess {

    private record Meta(String idColumn, String closeTimeColumn, String closeReasonColumn, Set<String> fields) {
    }

    private static final Map<DomainObjectType, Meta> META = Map.of(
            DomainObjectType.TICKET, new Meta("TICKET_ID", "TICKET_CLOSE_TIME", "TICKET_CLOSE_REASON",
                    Set.of("TICKET_TITLE", "TICKET_TYPE", "TICKET_PRIORITY", "TICKET_REQUESTER_ID",
                            "TICKET_DESC", "TICKET_CLOSE_REASON")),
            DomainObjectType.REQUIREMENT, new Meta("REQUIREMENT_ID", "REQUIREMENT_CLOSE_TIME",
                    "REQUIREMENT_CLOSE_REASON",
                    Set.of("REQUIREMENT_TITLE", "REQUIREMENT_PRIORITY", "REQUIREMENT_SOURCE",
                            "REQUIREMENT_SOURCE_REMARK", "REQUIREMENT_TYPE", "MODULE_ID", "REQUIREMENT_DESC",
                            "REQUIREMENT_CLOSE_REASON")),
            DomainObjectType.STORY, new Meta("STORY_ID", "STORY_CLOSE_TIME", "STORY_CLOSE_REASON",
                    Set.of("STORY_TITLE", "STORY_TYPE", "STORY_PRIORITY", "STORY_DESC", "STORY_POINT",
                            "STORY_ESTIMATE_HOUR", "STORY_ACCEPTANCE_CRITERIA", "SPRINT_ID", "RELEASE_ID",
                            "STORY_CLOSE_REASON")),
            DomainObjectType.BUG, new Meta("BUG_ID", "BUG_CLOSE_TIME", "BUG_CLOSE_REASON",
                    Set.of("BUG_TITLE", "BUG_DESC", "BUG_TYPE", "BUG_PRIORITY", "ENV_ID", "TEST_CASE_RUN_ID",
                            "STORY_ID", "SPRINT_ID", "FOUND_RELEASE_ID", "RELEASE_ID", "BUG_CLOSE_REASON")));

    private final JdbcTemplate jdbc;

    public JdbcStatusSubjectAccess(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private static Meta meta(DomainObjectType type) {
        Meta m = type == null ? null : META.get(type);
        if (m == null) {
            throw new ValidationFailedException("该对象类型不支持状态引擎: " + type, "objectType");
        }
        return m;
    }

    @Override
    public Optional<SubjectState> load(DomainObjectType type, long objectId) {
        Meta m = meta(type);
        String sql = "SELECT PROJECT_ID, STATUS_ID, " + m.closeTimeColumn() + ", " + m.closeReasonColumn()
                + " FROM " + type.name() + " WHERE " + m.idColumn() + " = ? AND DELETED_FLAG = false";
        List<SubjectState> rows = jdbc.query(sql, (rs, i) -> {
            Timestamp ts = rs.getTimestamp(3);
            return new SubjectState(rs.getLong(1), rs.getLong(2),
                    ts == null ? null : ts.toLocalDateTime(), rs.getString(4));
        }, objectId);
        return rows.stream().findFirst();
    }

    @Override
    public String closeReasonColumn(DomainObjectType type) {
        return meta(type).closeReasonColumn();
    }

    @Override
    public Object fieldValue(DomainObjectType type, long objectId, String field) {
        Meta m = meta(type);
        if (field == null || !m.fields().contains(field)) {
            throw new ValidationFailedException("流转条件配置了不受支持的字段: " + field, "field");
        }
        String sql = "SELECT " + field + " FROM " + type.name() + " WHERE " + m.idColumn()
                + " = ? AND DELETED_FLAG = false";
        List<Object> rows = jdbc.query(sql, (rs, i) -> rs.getObject(1), objectId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    @Override
    public void updateStatus(DomainObjectType type, long objectId, long expectedStatusId, long toStatusId,
            LocalDateTime closeTime, String closeReason, long operatorId, LocalDateTime now) {
        Meta m = meta(type);
        String sql = "UPDATE " + type.name() + " SET STATUS_ID = ?, " + m.closeTimeColumn() + " = ?, "
                + m.closeReasonColumn() + " = ?, UPDATED_BY = ?, UPDATED_TIME = ?, ROW_VERSION = ROW_VERSION + 1"
                + " WHERE " + m.idColumn() + " = ? AND STATUS_ID = ? AND DELETED_FLAG = false";
        int updated = jdbc.update(sql, toStatusId,
                closeTime == null ? null : Timestamp.valueOf(closeTime), closeReason,
                operatorId, Timestamp.valueOf(now), objectId, expectedStatusId);
        if (updated != 1) {
            throw new OptimisticLockConflictException("对象状态已被他人修改,请刷新后重试");
        }
    }

    @Override
    public long countUnfinishedChildren(DomainObjectType type, long objectId) {
        String sql;
        if (type == DomainObjectType.REQUIREMENT) {
            sql = "SELECT COUNT(*) FROM STORY s JOIN STATUS st ON st.STATUS_ID = s.STATUS_ID"
                    + " WHERE s.REQUIREMENT_ID = ? AND s.DELETED_FLAG = false AND st.STATUS_CATEGORY <> 'DONE'";
        } else if (type == DomainObjectType.STORY) {
            sql = "SELECT COUNT(*) FROM TASK WHERE STORY_ID = ? AND DELETED_FLAG = false"
                    + " AND TASK_STATUS NOT IN ('DONE', 'CANCELLED')";
        } else {
            return 0;
        }
        Long n = jdbc.queryForObject(sql, Long.class, objectId);
        return n == null ? 0 : n;
    }

    @Override
    public long countOpenBugs(long storyId) {
        String sql = "SELECT COUNT(*) FROM BUG b JOIN STATUS st ON st.STATUS_ID = b.STATUS_ID"
                + " WHERE b.STORY_ID = ? AND b.DELETED_FLAG = false AND st.STATUS_CATEGORY <> 'DONE'";
        Long n = jdbc.queryForObject(sql, Long.class, storyId);
        return n == null ? 0 : n;
    }
}
