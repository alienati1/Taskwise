package com.taskwise.migration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Flyway 迁移集成测试(任务 1.5)。使用真实 PostgreSQL 容器和纯 Flyway API,不启动 Spring 上下文,
 * 因此不需要 JWT_SECRET 等应用配置。
 *
 * <p>覆盖:V1~V3 全量执行、部分唯一索引(WHERE DELETED_FLAG = false)、JSONB 列、DEFAULT_* 种子数据。
 *
 * <p>Validates: Requirements 1.5, 4.10, 29.1
 */
@Testcontainers
class FlywayMigrationIntegrationTest {

  private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

  @BeforeAll
  static void migrate() {
    POSTGRES.start();
    Flyway.configure()
        .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
        .locations("classpath:db/migration")
        .load()
        .migrate();
  }

  @AfterAll
  static void stop() {
    POSTGRES.stop();
  }

  private static Connection connect() throws SQLException {
    return DriverManager.getConnection(
        POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
  }

  private static long count(String sql) throws SQLException {
    try (Connection c = connect();
        Statement s = c.createStatement();
        ResultSet rs = s.executeQuery(sql)) {
      rs.next();
      return rs.getLong(1);
    }
  }

  private static void exec(String sql) throws SQLException {
    try (Connection c = connect();
        Statement s = c.createStatement()) {
      s.execute(sql);
    }
  }

  @Test
  void migrationsV1ToV3AllApplied() {
    Flyway flyway =
        Flyway.configure()
            .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
            .locations("classpath:db/migration")
            .load();
    MigrationInfo[] applied = flyway.info().applied();
    assertThat(applied).hasSizeGreaterThanOrEqualTo(3);
    assertThat(applied[0].getVersion().getVersion()).isEqualTo("1");
    assertThat(applied[1].getVersion().getVersion()).isEqualTo("2");
    assertThat(applied[2].getVersion().getVersion()).isEqualTo("3");
    for (MigrationInfo info : applied) {
      assertThat(info.getState().isApplied()).isTrue();
      assertThat(info.getState().isFailed()).isFalse();
    }
    assertThat(flyway.info().pending()).isEmpty();
  }

  @Test
  void keyTablesFromEachMigrationExist() throws SQLException {
    for (String table :
        new String[] {
          "org", "user", "project", "story_change_log", "attachment_config", "operation_log",
          "default_status", "default_status_transition", "default_status_transition_rule",
          "default_enum_item", "default_notify_template"
        }) {
      assertThat(
              count(
                  "SELECT count(*) FROM information_schema.tables "
                      + "WHERE table_schema = 'public' AND table_name = '"
                      + table
                      + "'"))
          .as("table %s", table)
          .isEqualTo(1);
    }
  }

  @Test
  void partialUniqueIndexOnlyAppliesToNonDeletedRows() throws SQLException {
    String name = "org-partial-unique";
    exec(
        "INSERT INTO ORG (ORG_NAME, CREATED_BY, UPDATED_BY) VALUES ('" + name + "', 0, 0)");

    // 未删除记录重名被拒绝。
    assertThatThrownBy(
            () ->
                exec(
                    "INSERT INTO ORG (ORG_NAME, CREATED_BY, UPDATED_BY) VALUES ('"
                        + name
                        + "', 0, 0)"))
        .isInstanceOf(SQLException.class)
        .hasMessageContaining("uk_org_name");

    // 区分大小写:大小写不同的名称可共存。
    exec(
        "INSERT INTO ORG (ORG_NAME, CREATED_BY, UPDATED_BY) VALUES ('"
            + name.toUpperCase()
            + "', 0, 0)");

    // 逻辑删除后释放唯一键,且已删除记录之间可以同名。
    exec("UPDATE ORG SET DELETED_FLAG = true WHERE ORG_NAME = '" + name + "'");
    exec("INSERT INTO ORG (ORG_NAME, CREATED_BY, UPDATED_BY) VALUES ('" + name + "', 0, 0)");
    exec("UPDATE ORG SET DELETED_FLAG = true WHERE ORG_NAME = '" + name + "'");
    exec("INSERT INTO ORG (ORG_NAME, CREATED_BY, UPDATED_BY) VALUES ('" + name + "', 0, 0)");

    assertThat(count("SELECT count(*) FROM ORG WHERE ORG_NAME = '" + name + "'")).isEqualTo(3);
    assertThat(
            count(
                "SELECT count(*) FROM ORG WHERE ORG_NAME = '" + name + "' AND DELETED_FLAG = false"))
        .isEqualTo(1);
  }

  @Test
  void jsonbColumnStoresAndQueriesJson() throws SQLException {
    assertThat(
            count(
                "SELECT count(*) FROM information_schema.columns WHERE table_name = 'attachment_config' "
                    + "AND column_name = 'attachment_compress_param' AND data_type = 'jsonb'"))
        .isEqualTo(1);
    assertThat(
            count(
                "SELECT count(*) FROM information_schema.columns WHERE table_name = 'story_change_log' "
                    + "AND column_name = 'story_change_snapshot' AND data_type = 'jsonb'"))
        .isEqualTo(1);
    assertThat(
            count(
                "SELECT count(*) FROM information_schema.columns WHERE table_name = 'operation_log' "
                    + "AND column_name = 'operation_detail' AND data_type = 'jsonb'"))
        .isEqualTo(1);

    try (Connection c = connect();
        PreparedStatement ps =
            c.prepareStatement(
                "INSERT INTO ATTACHMENT_CONFIG (ATTACHMENT_STORAGE_TYPE, ATTACHMENT_STORAGE_PATH, "
                    + "ATTACHMENT_MAX_SIZE_MB, ATTACHMENT_ALLOWED_EXTENSIONS, ATTACHMENT_COMPRESS_PARAM, "
                    + "CREATED_BY, UPDATED_BY) VALUES ('LOCAL', '/tmp/a', 10, 'png', "
                    + "CAST(? AS jsonb), 0, 0)")) {
      ps.setString(1, "{\"quality\": 80, \"maxWidth\": 1920}");
      ps.executeUpdate();
    }
    assertThat(
            count(
                "SELECT count(*) FROM ATTACHMENT_CONFIG "
                    + "WHERE (ATTACHMENT_COMPRESS_PARAM->>'quality')::int = 80"))
        .isEqualTo(1);

    // 非法 JSON 被数据库拒绝。
    assertThatThrownBy(
            () ->
                exec(
                    "INSERT INTO ATTACHMENT_CONFIG (ATTACHMENT_STORAGE_TYPE, ATTACHMENT_STORAGE_PATH, "
                        + "ATTACHMENT_MAX_SIZE_MB, ATTACHMENT_ALLOWED_EXTENSIONS, ATTACHMENT_COMPRESS_PARAM, "
                        + "CREATED_BY, UPDATED_BY) VALUES ('LOCAL', '/tmp/b', 10, 'png', "
                        + "'{not json', 0, 0)"))
        .isInstanceOf(SQLException.class);
  }

  @Test
  void onlyOneActiveAttachmentConfigAllowed() throws SQLException {
    String insertActive =
        "INSERT INTO ATTACHMENT_CONFIG (ATTACHMENT_STORAGE_TYPE, ATTACHMENT_STORAGE_PATH, "
            + "ATTACHMENT_MAX_SIZE_MB, ATTACHMENT_ALLOWED_EXTENSIONS, ATTACHMENT_CONFIG_ACTIVE_FLAG, "
            + "CREATED_BY, UPDATED_BY) VALUES ('LOCAL', '/tmp/active', 10, 'png', true, 0, 0)";
    exec("UPDATE ATTACHMENT_CONFIG SET ATTACHMENT_CONFIG_ACTIVE_FLAG = false");
    exec(insertActive);
    assertThatThrownBy(() -> exec(insertActive)).isInstanceOf(SQLException.class);
    exec("UPDATE ATTACHMENT_CONFIG SET DELETED_FLAG = true WHERE ATTACHMENT_CONFIG_ACTIVE_FLAG = true");
    exec(insertActive);
  }

  @Test
  void defaultSeedDataExists() throws SQLException {
    // 四种对象类型各有且仅有一个初始状态。
    for (String type : new String[] {"TICKET", "REQUIREMENT", "STORY", "BUG"}) {
      assertThat(
              count(
                  "SELECT count(*) FROM DEFAULT_STATUS WHERE STATUS_OBJECT_TYPE = '"
                      + type
                      + "' AND STATUS_INITIAL_FLAG = true"))
          .as("initial status of %s", type)
          .isEqualTo(1);
      assertThat(
              count("SELECT count(*) FROM DEFAULT_STATUS_TRANSITION WHERE STATUS_OBJECT_TYPE = '" + type + "'"))
          .as("transitions of %s", type)
          .isPositive();
    }

    // 默认状态流转规则存在,且 JSONB 参数可查询。
    assertThat(count("SELECT count(*) FROM DEFAULT_STATUS_TRANSITION_RULE")).isPositive();
    assertThat(
            count(
                "SELECT count(*) FROM DEFAULT_STATUS_TRANSITION_RULE WHERE STATUS_OBJECT_TYPE = 'BUG' "
                    + "AND FROM_STATUS_CODE = 'CONFIRMED' AND TO_STATUS_CODE = 'CLOSED' "
                    + "AND STATUS_TRANSITION_RULE_PARAM->>'field' = 'BUG_CLOSE_REASON'"))
        .isEqualTo(1);

    // 优先级 P0~P3 对 6 个字段齐全。
    assertThat(
            count(
                "SELECT count(*) FROM DEFAULT_ENUM_ITEM WHERE ENUM_ITEM_FIELD LIKE '%\\_PRIORITY' "
                    + "AND ENUM_ITEM_CODE IN ('P0', 'P1', 'P2', 'P3')"))
        .isEqualTo(24);
    assertThat(count("SELECT count(*) FROM DEFAULT_ENUM_ITEM")).isGreaterThan(24);

    // EMAIL、IN_APP、WEBHOOK 三种渠道各有一个默认模板。
    assertThat(count("SELECT count(*) FROM DEFAULT_NOTIFY_TEMPLATE")).isEqualTo(3);
    assertThat(
            count(
                "SELECT count(DISTINCT NOTIFY_CHANNEL_TYPE) FROM DEFAULT_NOTIFY_TEMPLATE "
                    + "WHERE NOTIFY_CHANNEL_TYPE IN ('EMAIL', 'IN_APP', 'WEBHOOK')"))
        .isEqualTo(3);
  }
}
