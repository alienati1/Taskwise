

# Implementation Plan: Taskwise Core

## Overview

按 design.md 的技术选型(Java 21、Spring Boot 3.2、Spring Data JPA/Hibernate、PostgreSQL 15、Flyway、Spring Security + JWT、JUnit 5 + jqwik + Testcontainers)分层增量实现。顺序为:工程骨架与数据库迁移 → 通用数据约定(审计、乐观锁、软删除、只追加、JSON、外键可空性) → 权限与系统参数 → 组织/用户/角色 → 状态配置与 Status_Engine → 项目/迭代/发布 → 研发对象 → Change_Service → Attachment_Service → Operation_Logger/Archive_Job → Notification_Engine → 集成联调。

每个横切引擎先独立实现并通过自身测试,最后在集成阶段通过领域事件与各业务服务接线,避免出现未被使用的孤立代码。属性测试使用 jqwik,每条属性至少 100 次迭代,并在测试方法上以 `// Feature: taskwise-core, Property {编号}: {标题}` 标注。

## Tasks

- [x] 1. 工程骨架与数据库迁移
  - [x] 1.1 初始化 Spring Boot 工程与公共基础
    - 创建 Gradle/Maven 工程(Java 21、Spring Boot 3.2),引入 Web、Validation、Data JPA、Security、Flyway、PostgreSQL 驱动、Jackson、jqwik、Testcontainers、AssertJ、Awaitility
    - 建立包结构:`api`(controller)、`service`、`engine`(status/change/attachment/notify/log/archive)、`domain`、`repo`、`common`
    - 定义领域异常体系(`OptimisticLockConflictException`、`AppendOnlyViolationException`、`PermissionDeniedException`、`DuplicateKeyException`、`InvalidTransitionException`、`TransitionRuleViolationException`、`ReferentialIntegrityException`、`InvalidJsonException`、`AttachmentValidationException`)与统一错误响应结构及 `@ControllerAdvice`
    - 配置可控的 `Clock` Bean 与 jqwik 默认 100 次迭代
    - _Requirements: 1.3, 1.8_

  - [x] 1.2 编写 Flyway 迁移 V1:组织、用户与项目基础表
    - 创建 ORG、DEP、USER、PROJECT_ROLE、ROLE_PERMISSION、PROJECT、PROJECT_MEMBER、SPRINT、MODULE、RELEASE、ENV 表及唯一索引
    - 唯一索引使用 `WHERE DELETED_FLAG = false` 的部分唯一索引;普通表包含 Audit_Fields
    - _Requirements: 1.1, 1.5, 2.1, 3.1, 3.2, 3.4, 4.1, 5.1_

  - [x] 1.3 编写 Flyway 迁移 V2:研发对象与关联表
    - 创建 TICKET、REQUIREMENT、REQUIREMENT_RELATION、STORY、TASK、WORKLOG、TEST_CASE、TEST_CASE_STEP、TEST_CASE_RUN、BUG、TEST_REPORT、RACI、NOTE、TAG、OBJECT_TAG 表
    - 按 domain-model.md 与需求 28 设置外键可空性白名单与唯一索引
    - _Requirements: 1.1, 7.3, 8.1, 8.2, 9.1, 11.2, 12.1, 14.2, 28.1_

  - [x] 1.4 编写 Flyway 迁移 V3:配置、日志、通知与附件表及默认种子数据
    - 创建 STATUS、STATUS_TRANSITION、STATUS_TRANSITION_ROLE、STATUS_TRANSITION_RULE、STATUS_LOG、ENUM_ITEM、STORY_CHANGE_LOG、ATTACHMENT、ATTACHMENT_CONFIG、OPERATION_LOG、OPERATION_LOG_ARCHIVE、ARCHIVE_POLICY、ARCHIVE_JOB_LOG、NOTIFY_RULE(及子表)、NOTIFY_TEMPLATE、NOTIFY_RECORD 表
    - JSON 字段使用 `JSONB`;只追加表不含 UPDATED_*、ROW_VERSION、DELETED_FLAG
    - 写入系统默认状态、流转、角色限制、流转条件、枚举项、通知模板种子数据
    - _Requirements: 1.6, 4.10, 16.4, 17.14, 20.16, 22.1, 23.1, 24.1, 25.1, 29.1_

  - [x]* 1.5 编写迁移集成测试
    - 使用 Testcontainers 启动 PostgreSQL,验证 Flyway 迁移可全量执行、部分唯一索引与 JSONB 列生效、默认种子数据存在
    - _Requirements: 1.5, 4.10, 29.1_

- [x] 2. 通用数据约定
  - [x] 2.1 实现审计、乐观锁与软删除基类
    - 实现 `BaseEntity`(Audit_Fields、`@Version` 映射 `ROW_VERSION`、`DELETED_FLAG`)与 `AppendOnlyEntity`
    - 通过 `@SQLRestriction`/仓库基类默认过滤已删除记录;Hibernate 乐观锁异常转换为"版本冲突"错误;审计字段由 `AuditorAware` 与注入的 `Clock` 填充
    - _Requirements: 1.1, 1.2, 1.3, 1.4, 1.6_

  - [x]* 2.2 编写属性测试:乐观锁更新与冲突拒绝
    - **Property 1: 乐观锁更新与冲突拒绝**
    - **Validates: Requirements 1.2, 1.3**

  - [x] 2.3 实现只追加表保护
    - 对 STATUS_LOG、STORY_CHANGE_LOG、TEST_CASE_RUN、ARCHIVE_JOB_LOG 禁用 update/delete(`@Immutable` 加仓库层拒绝并抛出 `AppendOnlyViolationException`)
    - _Requirements: 1.6, 1.8, 11.7_

  - [x]* 2.4 编写属性测试:只追加表拒绝任何修改与删除
    - **Property 4: 只追加表拒绝任何修改与删除**
    - **Validates: Requirements 1.6, 1.8, 11.7**

  - [x] 2.5 实现逻辑删除与多态关联级联软删除服务
    - 实现 `SoftDeleteService`:同一事务内按对象类型路由到 RACI、Note、Object_Tag、Attachment 仓库并置删除标记,任一失败整体回滚
    - 确保已删除记录不占用唯一键
    - _Requirements: 1.4, 1.5, 1.7, 1.9_

  - [x]* 2.6 编写属性测试:逻辑删除保留数据且唯一性仅在未删除范围内生效
    - **Property 2: 逻辑删除保留数据且唯一性仅在未删除范围内生效**
    - **Validates: Requirements 1.4, 1.5**

  - [x]* 2.7 编写属性测试:级联软删除的原子性
    - **Property 3: 对象删除级联软删除多态关联,且该过程是原子的**
    - **Validates: Requirements 1.7, 1.9**

  - [x] 2.8 实现 JSON 字段编解码组件
    - 实现 `JsonFieldCodec`:UTF-8 序列化/解析/格式化,写入前校验非空、语法合法、不超过 1 MB;读取失败返回含字段名与原因类别的 `InvalidJsonException`,不修改已存储内容
    - 提供 JPA `AttributeConverter` 供 `STORY_CHANGE_SNAPSHOT`、`OPERATION_DETAIL`、`ATTACHMENT_COMPRESS_PARAM`、`STATUS_TRANSITION_RULE_PARAM` 使用
    - _Requirements: 29.1, 29.2, 29.3, 29.4, 29.5_

  - [x]* 2.9 编写属性测试:JSON 字段往返一致性与非法输入拒绝
    - **Property 73: JSON 字段的往返一致性与非法输入拒绝**
    - **Validates: Requirements 29.1, 29.2, 29.3, 29.4, 29.5, 29.6**

  - [x] 2.10 实现外键可空性与引用校验组件
    - 实现 `ForeignKeyValidator`:内置需求 28.1 的可空白名单;白名单外的外键为 NULL 或省略即拒绝;白名单内非 NULL 值校验引用存在性与同项目一致性;NULL 不触发存在性校验
    - _Requirements: 28.1, 28.2, 28.3, 28.4_

  - [x]* 2.11 编写属性测试:外键可空性白名单
    - **Property 10: 外键可空性白名单**
    - **Validates: Requirements 28.1, 28.2, 28.4**

- [x] 3. 权限与系统参数
  - [x] 3.1 实现认证与权限校验
    - 实现 JWT 过滤器、`Operator` 上下文、自定义 `PermissionEvaluator`:组织级操作校验 `USER_ADMIN_FLAG`,项目级操作校验 Project_Member 角色所含 7 个 `Permission_Code`
    - 停用用户登录拒绝;校验失败返回权限不足且不改变数据
    - _Requirements: 2.4, 2.7, 3.5, 3.6_

  - [x]* 3.2 编写属性测试:基于权限点的操作门禁
    - **Property 8: 基于权限点的操作门禁(RBAC)**
    - **Validates: Requirements 2.7, 3.5, 3.6, 19.8, 20.6, 20.7, 22.9, 22.10, 23.2, 24.11, 25.9, 27.3**

  - [x] 3.3 实现系统参数服务
    - 实现 `SystemParameterService`:四个参数的类型/范围校验、默认值、Admin 限定、修改后写入 `CONFIG` 类型 Operation_Log 事件、新值仅对其后操作生效
    - _Requirements: 27.1, 27.2, 27.3, 27.4, 27.5_

  - [x]* 3.4 编写属性测试:系统参数范围校验与生效时点
    - **Property 72: 系统参数的范围校验与生效时点**
    - **Validates: Requirements 27.4, 27.5**

- [x] 4. 组织、用户、角色与项目成员
  - [x] 4.1 实现组织、部门、用户服务
    - 实现 Org/Dep/User 的增删改查与 Controller;名称唯一校验(区分大小写)、非 EXTERNAL 用户 `DEP_ID` 必填、密码哈希存储且响应不回显、停用用户保留历史
    - _Requirements: 2.1, 2.2, 2.3, 2.4, 2.5, 2.6, 2.8, 2.9_

  - [x] 4.2 实现项目角色、权限点与项目成员服务
    - 实现 Project_Role 与 7 个权限点配置、`(ROLE_ID, ROLE_PERMISSION_CODE)` 唯一、`(PROJECT_ID, USER_ID)` 唯一、角色与项目同组织校验
    - _Requirements: 3.1, 3.2, 3.3, 3.4_

  - [x]* 4.3 编写属性测试:密码只存哈希且从不回显
    - **Property 6: 密码只存哈希且从不回显**
    - **Validates: Requirements 2.2**

  - [x]* 4.4 编写属性测试:停用用户的登录、通知与历史保留
    - **Property 7: 停用用户的登录、通知与历史保留**
    - **Validates: Requirements 2.4, 2.5, 2.6, 26.11**

- [ ] 5. Checkpoint - 基础层验证
  - Ensure all tests pass, ask the user if questions arise.

- [x] 6. 状态配置、枚举与 Status_Engine
  - [x] 6.1 实现状态配置服务
    - 实现 Status 的创建/修改/停用/删除:`(PROJECT_ID, STATUS_OBJECT_TYPE, STATUS_CODE)` 唯一、`STATUS_CODE` 不可改、初始状态恰为 1 且启用的 DONE 类别不少于 1、被使用状态禁止删除、初始状态禁止停用、停用前返回受影响数量并需确认、仅 `PROJECT_CONFIG` 可操作;任务/用例/迭代/发布/报告状态保持固定枚举
    - _Requirements: 16.5, 16.6, 19.1, 19.2, 19.3, 19.4, 19.5, 19.6, 19.7, 19.8_

  - [x]* 6.2 编写属性测试:状态配置的初始态与 DONE 态数量不变量
    - **Property 43: 状态配置的初始态与 DONE 态数量不变量**
    - **Validates: Requirements 19.2, 19.3**

  - [x]* 6.3 编写属性测试:状态的停用与删除限制
    - **Property 44: 状态的停用与删除限制**
    - **Validates: Requirements 19.4, 19.5, 19.6**

  - [x] 6.4 实现流转规则配置服务
    - 实现 Status_Transition、角色限制、流转条件的配置:四元组唯一、禁止自环、起终点同项目同对象类型、每个非初始启用状态至少一条入边(失败时列出缺少入边的状态名)
    - _Requirements: 20.3, 20.4, 20.5, 20.8, 20.16_

  - [x]* 6.5 编写属性测试:流转配置的唯一性、自环与跨类型校验
    - **Property 45: 流转配置的唯一性、自环与跨类型校验**
    - **Validates: Requirements 20.3, 20.4, 20.5**

  - [x] 6.6 实现 Status_Engine 与固定枚举状态机
    - 实现 `StatusEngine.execute/canTransition`:查找启用流转 → `PROJECT_EDIT` 与角色限制 → 逐条校验 `REQUIRE_FIELD`、`REQUIRE_RESPONSIBLE`、`REQUIRE_ACCOUNTABLE`、`REQUIRE_CHILDREN_DONE`、`REQUIRE_NO_OPEN_BUG`
    - 同一事务内更新状态、按 Status_Category 处理关闭时间/原因(首次进入 DONE 写入、DONE 内部流转保留、离开 DONE 清空)、写入 Status_Log 码值快照;缺陷关闭原因必填且不超过 255 字符;故事 `IN_TEST → ACCEPTED` 写 `COMPLETED`
    - 实现固定枚举对象(迭代、发布、任务、测试用例、测试报告)的白名单状态机组件,供各业务服务复用
    - 事务提交后发布 `StatusChangedEvent`
    - _Requirements: 6.3, 6.4, 6.5, 7.9, 7.10, 8.8, 8.9, 12.5, 12.6, 12.7, 14.6, 16.1, 16.2, 16.3, 20.1, 20.2, 20.6, 20.7, 20.8, 20.9, 20.10, 20.11, 20.12, 20.13, 20.14, 20.15, 20.17, 20.18_

  - [ ]* 6.7 编写属性测试:有限状态机的白名单流转
    - **Property 16: 有限状态机的白名单流转(跨对象通用核心属性)**
    - **Validates: Requirements 4.8, 4.9, 5.2, 5.3, 6.3, 6.4, 9.3, 9.4, 11.9, 13.3, 13.5, 20.1, 20.2**

  - [ ]* 6.8 编写属性测试:状态类别驱动的关闭字段不变量
    - **Property 20: 状态类别驱动的关闭字段不变量(跨对象通用核心属性)**
    - **Validates: Requirements 6.3, 6.4, 7.9, 7.10, 8.8, 8.9, 12.5, 12.6, 20.11, 20.12, 20.13**

  - [ ]* 6.9 编写属性测试:状态流转与 Status_Log 的原子性与码值快照
    - **Property 37: 状态流转与 Status_Log 的原子性、码值快照与不可变性(跨对象通用核心属性)**
    - **Validates: Requirements 16.1, 16.2, 16.3, 16.5, 16.6, 20.17, 20.18**

  - [ ]* 6.10 编写属性测试:REQUIRE_CHILDREN_DONE 与 REQUIRE_NO_OPEN_BUG 语义
    - **Property 46: 流转条件 REQUIRE_CHILDREN_DONE 与 REQUIRE_NO_OPEN_BUG 的语义**
    - **Validates: Requirements 20.14, 20.15**

  - [x] 6.11 实现项目枚举项服务
    - 实现 Enum_Item:仅允许类型/来源/优先级/关闭原因字段、`(PROJECT_ID, ENUM_ITEM_FIELD, ENUM_ITEM_CODE)` 唯一且编码不可改、业务字段写入时校验码值属于启用项、已使用项禁止删除、停用后启用项不得为 0、按 `ENUM_ITEM_SORT_NO` 排序、固定枚举拒绝修改、需 `PROJECT_CONFIG`
    - _Requirements: 24.1, 24.2, 24.3, 24.4, 24.5, 24.6, 24.7, 24.8, 24.9, 24.10, 24.11_

  - [x]* 6.12 编写属性测试:枚举项编码不可变与业务写入校验
    - **Property 61: 枚举项编码不可变与业务写入校验**
    - **Validates: Requirements 24.3, 24.4, 24.5**

  - [x]* 6.13 编写属性测试:枚举项停用历史保留、删除保护与最少启用项
    - **Property 62: 枚举项的停用历史保留、删除保护与最少启用项**
    - **Validates: Requirements 24.6, 24.7, 24.8**

  - [x]* 6.14 编写属性测试:枚举项按 SORT_NO 排序
    - **Property 63: 枚举项按 SORT_NO 排序**
    - **Validates: Requirements 24.9**

- [ ] 7. Checkpoint - Status_Engine 验证
  - Ensure all tests pass, ask the user if questions arise.

- [ ] 8. 项目、迭代与发布
  - [ ] 8.1 实现项目服务与默认配置复制
    - 实现项目创建/重命名(名称 1-100 字符、组织内唯一),创建时在同一事务内复制默认状态、流转、角色限制、流转条件、枚举项、通知模板,任一失败整体回滚
    - _Requirements: 4.1, 4.2, 4.10, 4.11_

  - [ ]* 8.2 编写属性测试:创建项目原子复制默认配置
    - **Property 17: 创建项目原子复制默认配置**
    - **Validates: Requirements 4.10, 4.11**

  - [ ] 8.3 实现迭代、模块、环境服务
    - 实现 Sprint 日期校验、启动(受 `SPRINT_MAX_ACTIVE_COUNT` 限制)、完成(要求逐个处理未完成故事)、取消;Module/Env 名称校验与项目内唯一
    - _Requirements: 4.1, 4.2, 4.3, 4.4, 4.5, 4.6, 4.7, 4.8, 4.9_

  - [ ]* 8.4 编写属性测试:日期区间顺序校验
    - **Property 13: 日期区间顺序校验**
    - **Validates: Requirements 4.3, 9.1, 9.2**

  - [ ]* 8.5 编写属性测试:同时活跃迭代数上限
    - **Property 14: 同时活跃迭代数上限**
    - **Validates: Requirements 4.4, 4.5**

  - [ ]* 8.6 编写属性测试:迭代完成要求处理全部未完成故事
    - **Property 15: 迭代完成要求处理全部未完成故事**
    - **Validates: Requirements 4.6, 4.7**

  - [ ] 8.7 实现发布服务
    - 实现 Release 版本号项目内唯一、固定状态流转、`RELEASE_REQUIRE_STORY_DONE_FLAG` 开启时 `READY → RELEASED` 检查故事全部 DONE 并在失败时列出未完成故事 ID 与状态
    - _Requirements: 5.1, 5.2, 5.3, 5.4, 5.5_

  - [ ]* 8.8 编写属性测试:发布要求故事全部完成
    - **Property 18: 发布要求故事全部完成(受系统参数控制)**
    - **Validates: Requirements 5.4, 5.5**

- [ ] 9. 研发对象服务
  - [x] 9.1 实现 RACI 责任分配服务
    - 实现 RACI 分配:四元组唯一、每对象最多一个 `ACCOUNTABLE`、用户须为项目成员、`PROJECT_ID` 与对象一致
    - _Requirements: 14.1, 14.2, 14.3, 14.4, 14.5, 14.7_

  - [ ]* 9.2 编写属性测试:项目成员与 RACI 的唯一性及归属一致性
    - **Property 11: 项目成员与 RACI 的唯一性及归属一致性**
    - **Validates: Requirements 3.3, 3.4, 14.2, 14.3, 14.4, 14.7**

  - [ ] 9.3 实现工单服务
    - 实现 Ticket 增删改查,发起人与创建人独立且发起人无需为项目成员,状态流转委托 Status_Engine,工单与需求关联通过 Requirement_Relation
    - _Requirements: 6.1, 6.2, 6.6_

  - [ ]* 9.4 编写属性测试:工单发起人与创建人独立
    - **Property 19: 工单发起人与创建人独立**
    - **Validates: Requirements 6.1, 6.2**

  - [ ] 9.5 实现需求与需求关联服务
    - 实现 Requirement(`MODULE_ID` 可空且须同项目)与 Requirement_Relation:三元组唯一、对象类型与关联类型匹配、禁止自环与前驱/后继成环、需求间关系只存一条并支持双向查询
    - _Requirements: 7.1, 7.2, 7.3, 7.4, 7.5, 7.6, 7.7, 7.8_

  - [ ]* 9.6 编写属性测试:需求关联的类型限制、唯一性、自环/成环与双向可查
    - **Property 21: 需求关联的类型限制、唯一性、自环/成环与双向可查**
    - **Validates: Requirements 7.3, 7.4, 7.5, 7.6, 7.7**

  - [ ] 9.7 实现故事服务
    - 实现 Story:`REQUIREMENT_ID` 必填且同项目、`SPRINT_ID`/`RELEASE_ID` 可空且同项目、点数与预估工时互不换算、`STORY_RANK` 排序只更新被移动故事
    - _Requirements: 8.1, 8.2, 8.3, 8.4, 8.5, 8.6, 8.7_

  - [ ]* 9.8 编写属性测试:故事点数与预估工时互不换算
    - **Property 22: 故事点数与预估工时互不换算**
    - **Validates: Requirements 8.5**

  - [ ]* 9.9 编写属性测试:故事排序只更新被移动项
    - **Property 23: 故事排序只更新被移动项**
    - **Validates: Requirements 8.6, 8.7**

  - [ ] 9.10 实现任务服务
    - 实现 Task:`STORY_ID` 必填、日期校验、创建时 `TASK_BASE_VERSION` 取故事当前版本、固定状态机流转、仅责任人可重新打开、系统态不可手动设置、系统态下拒绝开始/完成/登记工时
    - _Requirements: 9.1, 9.2, 9.3, 9.4, 9.5, 9.6, 9.7, 9.8, 9.9_

  - [ ]* 9.11 编写属性测试:任务重新打开仅限责任人
    - **Property 24: 任务重新打开仅限责任人且重置联动字段**
    - **Validates: Requirements 9.5, 9.6**

  - [ ]* 9.12 编写属性测试:任务创建时版本基线与系统态保护
    - **Property 25: 任务创建时版本基线与系统态保护**
    - **Validates: Requirements 9.7, 9.8**

  - [ ]* 9.13 编写属性测试:系统联动状态下任务操作受限
    - **Property 26: 系统联动状态下任务操作受限(跨操作通用)**
    - **Validates: Requirements 9.9, 10.7**

  - [ ] 9.14 实现工时服务
    - 实现 Worklog:工时大于 0、同用户同日合计不超过 24 小时、同事务内重算 `TASK_ACTUAL_HOUR`、该字段只读、仅登记人或 `PROJECT_ADMIN` 可修改/删除
    - _Requirements: 10.1, 10.2, 10.3, 10.4, 10.5, 10.6, 10.7_

  - [ ]* 9.15 编写属性测试:工时登记的数值与当日合计约束
    - **Property 27: 工时登记的数值与当日合计约束**
    - **Validates: Requirements 10.1, 10.2**

  - [ ]* 9.16 编写属性测试:工时汇总一致性与只读性
    - **Property 28: 工时汇总一致性与只读性**
    - **Validates: Requirements 10.3, 10.4, 10.5**

  - [ ]* 9.17 编写属性测试:工时记录的编辑权限
    - **Property 29: 工时记录的编辑权限**
    - **Validates: Requirements 10.6**

  - [ ] 9.18 实现测试用例与执行记录服务
    - 实现 Test_Case(须关联已存在故事、`PROJECT_ID` 取自故事、初始 `DRAFT`、`DRAFT → READY → DEPRECATED` 单向流转)、步骤编号连续、Test_Case_Run 仅 `READY` 用例可新增且结果取值受限、`SPRINT_ID` 可空
    - _Requirements: 11.1, 11.2, 11.3, 11.4, 11.5, 11.6, 11.7, 11.8, 11.9_

  - [ ]* 9.19 编写属性测试:测试用例创建归属与步骤编号连续性
    - **Property 30: 测试用例创建归属与步骤编号连续性**
    - **Validates: Requirements 11.1, 11.2**

  - [ ]* 9.20 编写属性测试:测试用例执行的前置状态与结果取值校验
    - **Property 31: 测试用例执行的前置状态与结果取值校验**
    - **Validates: Requirements 11.3, 11.4, 11.5**

  - [ ] 9.21 实现缺陷服务
    - 实现 Bug:六个可选外键自由组合并校验存在性与同项目、由执行记录创建且未指定故事时默认取用例所属故事、关闭原因必填且不超过 255 字符(通过 Status_Engine)
    - _Requirements: 12.1, 12.2, 12.3, 12.4, 12.7, 12.8_

  - [ ]* 9.22 编写属性测试:缺陷可选外键自由组合与默认关联故事
    - **Property 32: 缺陷可选外键的自由组合与默认关联故事**
    - **Validates: Requirements 12.1, 12.2, 12.4**

  - [ ]* 9.23 编写属性测试:执行记录与缺陷的引用基数
    - **Property 33: 执行记录与缺陷的引用基数**
    - **Validates: Requirements 12.3**

  - [ ]* 9.24 编写属性测试:缺陷关闭原因的必填与长度限制
    - **Property 34: 缺陷关闭原因的必填与长度限制**
    - **Validates: Requirements 12.7**

  - [ ] 9.25 实现测试报告服务
    - 生成报告时写入覆盖率、执行覆盖率、用例数、缺陷数、已解决缺陷数快照;仅允许 `DRAFT → PUBLISHED`;已发布报告拒绝修改
    - _Requirements: 13.1, 13.2, 13.3, 13.4, 13.5_

  - [ ]* 9.26 编写属性测试:测试报告快照不可变与发布后不可修改
    - **Property 35: 测试报告快照生成后不可变,且发布后整体不可修改**
    - **Validates: Requirements 13.1, 13.2, 13.3, 13.4, 13.5**

  - [ ] 9.27 实现备注与标签服务
    - 实现 Note(去除首尾空白后 1-10000 字符,记录 `PROJECT_ID`)与 Tag(名称 1-50 字符、项目内区分大小写唯一)、Object_Tag 三元组唯一、同项目与对象类型范围校验
    - _Requirements: 15.1, 15.2, 15.3, 15.4, 15.5, 15.6_

  - [ ]* 9.28 编写属性测试:备注与标签的内容校验及打标签唯一性
    - **Property 36: 备注与标签的内容校验及打标签唯一性**
    - **Validates: Requirements 15.1, 15.2, 15.4, 15.5, 15.6**

  - [ ] 9.29 实现项目成员移出流程
    - 在项目成员服务中实现移出:检查未完成 `RESPONSIBLE`/`ACCOUNTABLE` 对象并返回数量;转交完成后同一事务内逻辑删除其余 RACI 与成员记录并写入 Operation_Log,任一步失败整体回滚
    - _Requirements: 3.7, 3.8, 3.9, 3.10_

  - [ ]* 9.30 编写属性测试:移出项目成员要求先转交未完成责任
    - **Property 12: 移出项目成员要求先转交未完成责任**
    - **Validates: Requirements 3.7, 3.8, 3.9, 3.10**

  - [ ]* 9.31 编写属性测试:必填字段与外键存在性/项目一致性校验
    - **Property 9: 必填字段与外键存在性/项目一致性校验**
    - **Validates: Requirements 2.9, 7.8, 8.1, 8.3, 8.4, 9.1, 9.2, 12.8, 14.5, 28.3**

- [ ] 10. Checkpoint - 业务对象验证
  - Ensure all tests pass, ask the user if questions arise.

- [ ] 11. Change_Service(故事版本与变更)
  - [ ] 11.1 实现故事版本与快照基础能力
    - 故事创建时 `STORY_VERSION` 为 1;首次进入 `READY` 时写入版本 1 基线快照;`READY` 及以后且非 `CHANGING` 时拒绝修改 Snapshot_Field;`(STORY_ID, STORY_VERSION)` 唯一
    - _Requirements: 21.1, 21.2, 21.3, 21.4, 21.5, 21.12_

  - [ ]* 11.2 编写属性测试:故事版本号只在创建与完成变更时改变
    - **Property 47: 故事版本号只在创建与完成变更时改变**
    - **Validates: Requirements 21.1, 21.2, 21.3**

  - [ ]* 11.3 编写属性测试:故事快照字段的可写窗口
    - **Property 48: 故事快照字段的可写窗口**
    - **Validates: Requirements 21.4, 21.5**

  - [ ] 11.4 实现发起变更与完成变更
    - `startChange`:仅允许 `READY`/`IN_PROGRESS`/`IN_TEST`,同事务内将活跃任务置 `PARENT_CHANGING` 并记录 `TASK_STATUS_BEFORE_CHANGE`,并写 Status_Log
    - `finishChange`:原因必填;同事务内版本加 1、写 Story_Change_Log、任务转 `CHANGE_PENDING_CONFIRM`、发布通知事件并触发一次 `CHANGE` 事件;任一步失败整体回滚
    - _Requirements: 21.6, 21.7, 21.8, 21.9, 21.10, 21.11, 26.3_

  - [ ]* 11.5 编写属性测试:变更发起的允许起点与任务级联
    - **Property 49: 变更发起的允许起点与任务级联**
    - **Validates: Requirements 21.6, 21.7, 21.8**

  - [ ]* 11.6 编写属性测试:完成变更的原子多步操作与原因必填
    - **Property 50: 完成变更的原子多步操作与原因必填**
    - **Validates: Requirements 21.9, 21.10, 21.11, 21.12**

  - [ ] 11.7 实现离开变更、关闭级联、任务确认与版本标识
    - 离开 `CHANGING` 仅允许 `READY`/`IN_PROGRESS`/`IN_TEST`(默认选中取自 Status_Log 变更前状态);转入 `IN_TEST` 要求任务全部 `DONE`/`CANCELLED`;`CHANGING` 下关闭故事时 `PARENT_CHANGING` 任务转 `CANCELLED`
    - `confirmTaskChange`:仅 `RESPONSIBLE`;按决策恢复原状态(故事处于 `READY` 时落 `TODO`)或取消,更新 `TASK_BASE_VERSION` 并清空 `TASK_STATUS_BEFORE_CHANGE`
    - 实现"尚未确认最新变更"判定(仅 `TODO`/`IN_PROGRESS`/`BLOCKED`),进入 `CHANGING` 不改变测试用例状态
    - _Requirements: 21.13, 21.14, 21.15, 21.16, 21.17, 21.18, 21.19, 21.20, 21.21, 21.22, 21.23_

  - [ ]* 11.8 编写属性测试:离开 CHANGING 的目标态限制与提测前置条件
    - **Property 51: 离开 CHANGING 的目标态限制与提测前置条件**
    - **Validates: Requirements 21.13, 21.14, 21.15**

  - [ ]* 11.9 编写属性测试:CHANGING 状态下关闭故事的任务级联
    - **Property 52: CHANGING 状态下关闭故事的任务级联**
    - **Validates: Requirements 21.16**

  - [ ]* 11.10 编写属性测试:任务确认变更的三种结果与权限
    - **Property 53: 任务确认变更的三种结果与权限**
    - **Validates: Requirements 21.17, 21.18, 21.19, 21.20**

  - [ ]* 11.11 编写属性测试:任务版本确认标识的判定范围
    - **Property 54: 任务版本确认标识的判定范围**
    - **Validates: Requirements 21.21, 21.22**

  - [ ]* 11.12 编写属性测试:故事变更不影响测试用例状态
    - **Property 55: 故事变更不影响测试用例状态**
    - **Validates: Requirements 21.23**

- [ ] 12. Checkpoint - Change_Service 验证
  - Ensure all tests pass, ask the user if questions arise.

- [ ] 13. Attachment_Service
  - [ ] 13.1 实现附件配置的版本化管理
    - 修改配置时新增记录并设为生效、旧记录保留、同一时刻仅一条生效;写入 `CONFIG` 类型 Operation_Log 事件;仅 Admin 可修改
    - _Requirements: 17.14, 17.15_

  - [ ]* 13.2 编写属性测试:附件配置的版本化与生效范围
    - **Property 42: 附件配置的版本化与生效范围**
    - **Validates: Requirements 17.14, 17.15**

  - [ ] 13.3 实现附件上传与存储
    - 实现 `upload`:校验大小、空文件、扩展名白名单、按内容识别类型与扩展名一致性、`INLINE_IMAGE` 必须为图片;按配置压缩与重命名;存储键为相对存储根的路径并记录 `ATTACHMENT_CONFIG_ID`
    - 实现本地文件系统与 S3 兼容存储两种适配器,由 `ATTACHMENT_STORAGE_TYPE` 切换
    - _Requirements: 17.1, 17.2, 17.3, 17.4, 17.5, 17.6, 17.7, 18.3_

  - [ ]* 13.4 编写属性测试:附件上传校验
    - **Property 38: 附件上传校验**
    - **Validates: Requirements 17.2, 17.3, 17.4, 17.5, 17.6, 17.7, 18.3**

  - [ ] 13.5 实现 Markdown 内嵌引用解析、绑定与渲染
    - 实现 `attachment://ID` 引用的解析与格式化、`bindMarkdownReferences`(同事务绑定未绑定的 `INLINE_IMAGE`,无效引用整体拒绝并保持原内容)、`renderForDisplay`(替换为带鉴权下载地址,无对象访问权限不返回内容);Markdown 字段按原文保存
    - _Requirements: 17.8, 17.9, 17.10, 17.11, 18.1, 18.2, 18.4, 18.5, 18.6, 29.7_

  - [ ]* 13.6 编写属性测试:Markdown 内嵌引用的解析绑定与渲染权限
    - **Property 39: Markdown 内嵌引用的解析绑定与渲染权限(跨字段通用)**
    - **Validates: Requirements 17.8, 17.9, 17.10, 17.11, 18.4, 18.5, 18.6**

  - [ ]* 13.7 编写属性测试:Markdown 内嵌图片引用集合的往返一致性
    - **Property 74: Markdown 内嵌图片引用集合的往返一致性**
    - **Validates: Requirements 29.7, 29.8**

  - [ ]* 13.8 编写属性测试:文本字段原文保存
    - **Property 40: 文本字段原文保存(恒等属性)**
    - **Validates: Requirements 18.1**

  - [ ] 13.9 实现未绑定附件清理任务
    - 实现 `purgeUnbound` 定时任务:删除未绑定超过 `ATTACHMENT_UNBOUND_TTL_HOUR` 或已绑定对象但描述不再引用的 `INLINE_IMAGE`,被 Story_Change_Log 快照引用的附件一律保留
    - _Requirements: 17.12, 17.13_

  - [ ]* 13.10 编写属性测试:附件清理的保留条件
    - **Property 41: 附件清理的保留条件**
    - **Validates: Requirements 17.12, 17.13**

- [ ] 14. Operation_Logger 与 Archive_Job
  - [x] 14.1 实现 Operation_Logger
    - 实现 AOP/事件监听拦截 Controller 调用,事务提交后异步写入 Operation_Log(页面标识、固定 11 种操作类型、对象、结果、耗时、来源 IP、追踪标识);未登录事件允许组织/项目/对象为空;`OPERATION_DETAIL` 中密码/令牌/密钥字段脱敏并记录字段级修改前后值;配置修改写 `CONFIG`;写入失败触发告警且不影响业务
    - _Requirements: 22.1, 22.2, 22.3, 22.4, 22.5, 22.6, 22.7, 22.8_

  - [ ]* 14.2 编写属性测试:操作日志的敏感字段脱敏与字段级变更记录
    - **Property 56: 操作日志的敏感字段脱敏与字段级变更记录**
    - **Validates: Requirements 22.5, 22.7**

  - [ ]* 14.3 编写属性测试:操作日志的类型枚举与必填字段完整性
    - **Property 57: 操作日志的类型枚举与必填字段完整性**
    - **Validates: Requirements 22.1, 22.2, 22.6**

  - [x] 14.4 实现归档策略与 Archive_Job
    - 实现 Archive_Policy(`ARCHIVE_HOT_DAYS` 默认 90、范围 1-3650、仅 Admin 可改)与每日 02:00(组织时区)定时任务:每批最多 1000 条,同事务先写归档表再删热表;失败回滚该批并将 `ARCHIVE_JOB_LOG` 置 `FAIL`;同组织互斥(`RUNNING` 时不启动新任务);Status_Log 不归档
    - _Requirements: 23.1, 23.2, 23.3, 23.4, 23.5, 23.6, 23.7, 23.8, 23.11_

  - [ ]* 14.5 编写属性测试:归档策略取值范围校验
    - **Property 58: 归档策略取值范围校验**
    - **Validates: Requirements 23.1, 23.2**

  - [ ]* 14.6 编写属性测试:归档迁移的总量守恒与幂等
    - **Property 59: 归档迁移的总量守恒与幂等**
    - **Validates: Requirements 23.3, 23.4, 23.5, 23.6, 23.7**

  - [ ] 14.7 实现操作日志查询路由
    - 实现查询接口(需 `LOG_VIEW`):时间范围全早于分界时间只查归档表;跨越时联合热表与归档表,按 `OPERATION_TIME` 倒序并去重
    - _Requirements: 22.9, 22.10, 23.9, 23.10_

  - [ ]* 14.8 编写属性测试:操作日志查询路由与去重排序
    - **Property 60: 操作日志查询路由与去重排序**
    - **Validates: Requirements 23.9, 23.10**

- [x] 15. Notification_Engine
  - [x] 15.1 实现通知规则与模板配置服务
    - 实现 Notify_Rule 与 Notify_Template:名称非空、不超过 100 字符且项目内唯一;启用必需项校验;对象范围限定;渠道-模板一一对应且渠道一致;`STATUS_CHANGE` 目标状态码合法;WEBHOOK 的 URL 必填(不超过 2048)、Secret 加密存储且查询不回显;模板占位符白名单;被引用模板禁止删除;需 `PROJECT_CONFIG`
    - _Requirements: 25.1, 25.2, 25.3, 25.4, 25.5, 25.6, 25.7, 25.8, 25.9_

  - [ ]* 15.2 编写属性测试:通知规则启用的必需项与对象/渠道一致性校验
    - **Property 64: 通知规则启用的必需项与对象/渠道一致性校验**
    - **Validates: Requirements 25.2, 25.3, 25.4**

  - [ ]* 15.3 编写属性测试:通知场景目标状态码与模板占位符合法性
    - **Property 65: 通知场景目标状态码与模板占位符合法性**
    - **Validates: Requirements 25.5, 25.7**

  - [ ]* 15.4 编写属性测试:Webhook 渠道的必填与密钥不回显
    - **Property 66: Webhook 渠道的必填与密钥不回显**
    - **Validates: Requirements 25.6**

  - [ ]* 15.5 编写属性测试:被引用的通知模板禁止删除
    - **Property 67: 被引用的通知模板禁止删除**
    - **Validates: Requirements 25.8**

  - [x] 15.6 实现 Notification_Engine
    - 监听领域事件(`CREATE`/`STATUS_CHANGE`/`NOTE`/`CHANGE`),匹配启用规则;按 RACI 角色解出接收人、排除停用用户、去重并合并同接收人同渠道通知;`TICKET_REQUESTER_ID` 加入接收人且不重复;去重后为空则不生成记录
    - 按渠道渲染模板并保存主题/正文快照;异步发送,失败按 `NOTIFY_MAX_RETRY_COUNT` 重试后置 `FAILED`;WEBHOOK 每事件一条 `USER_ID` 为空的记录;`IN_APP` 已读标记幂等
    - _Requirements: 25.10, 26.1, 26.2, 26.3, 26.4, 26.5, 26.6, 26.7, 26.8, 26.9, 26.10, 26.11, 26.12_

  - [ ]* 15.7 编写属性测试:通知触发的去重与单事件单次性
    - **Property 68: 通知触发的去重与单事件单次性**
    - **Validates: Requirements 25.10, 26.2, 26.3, 26.4, 26.5**

  - [ ]* 15.8 编写属性测试:通知记录快照不可变与重试终态
    - **Property 69: 通知记录快照不可变与重试终态**
    - **Validates: Requirements 26.6, 26.7, 26.8**

  - [ ]* 15.9 编写属性测试:站内信已读标记的幂等性
    - **Property 70: 站内信已读标记的幂等性**
    - **Validates: Requirements 26.10**

  - [ ]* 15.10 编写属性测试:去重后接收人为空时不生成通知记录
    - **Property 71: 去重后接收人为空时不生成通知记录**
    - **Validates: Requirements 26.12**

- [ ] 16. 集成与接线
  - [ ] 16.1 接线领域事件与横切引擎
    - 在各业务服务中调用 `AttachmentService.bindMarkdownReferences` 保存 Markdown 字段并在读取时渲染;在对象创建、字段保存(仅发一次 `CHANGE`)、备注新增、状态变更、故事完成变更处事务提交后发布领域事件,连接 Notification_Engine 与 Operation_Logger;通用唯一性校验与权限门禁统一接入各服务
    - 对象删除统一走 `SoftDeleteService`;成员移出与配置修改写入 Operation_Log
    - _Requirements: 1.7, 17.8, 18.4, 22.1, 22.8, 26.1, 26.2_

  - [ ] 16.2 补全 REST Controller 与统一错误映射
    - 为全部服务补齐 Controller、DTO 与 Bean Validation;`@ControllerAdvice` 将领域异常映射为 400/403/409 响应,并附带字段名、冲突数量、未完成对象列表等结构化细节
    - _Requirements: 1.3, 1.8, 2.7, 20.2, 20.10, 29.4_

  - [ ]* 16.3 编写属性测试:作用域内名称/编码唯一性校验
    - **Property 5: 作用域内名称/编码唯一性校验**
    - **Validates: Requirements 2.1, 2.8, 3.1, 4.1, 4.2, 5.1, 15.3, 19.1, 24.2, 24.3, 25.1**

  - [ ]* 16.4 编写 API 集成测试
    - 使用 `@SpringBootTest` + MockMvc + Testcontainers 覆盖:创建项目后默认配置可查询、完整的需求 → 故事 → 任务 → 变更确认链路、状态流转触发 Status_Log/通知/操作日志、权限不足与并发冲突的错误响应结构
    - 为对象存储、邮件、Webhook 使用 Fake 实现
    - _Requirements: 1.3, 4.10, 16.1, 20.17, 21.9, 22.1, 26.1_

- [ ] 17. Final Checkpoint - 全量验证
  - Ensure all tests pass, ask the user if questions arise.

## Notes

- 标记 `*` 的子任务为可选(测试类),可跳过以加快 MVP;核心实现任务不可跳过
- 每个任务引用具体的需求条款,检查点用于增量验证
- 属性测试验证设计文档中 74 条通用正确性属性,单元测试与集成测试验证具体示例和边界
- 需求 22.3(日志写入对响应时间的影响)属性能类非功能需求,不纳入本计划的自动化属性测试
- 属性 5(唯一性)与属性 9(外键校验)覆盖多个对象类型,对应测试分别放在各服务就绪后的 16.3 与 9.31

## Task Dependency Graph

```json
{
  "waves": [
    { "id": 0, "tasks": ["1.1"] },
    { "id": 1, "tasks": ["1.2", "1.3", "1.4", "2.1", "2.8", "2.10"] },
    { "id": 2, "tasks": ["1.5", "2.2", "2.3", "2.5", "2.9", "2.11", "3.1", "3.3"] },
    { "id": 3, "tasks": ["2.4", "2.6", "2.7", "3.2", "3.4", "4.1", "4.2"] },
    { "id": 4, "tasks": ["4.3", "4.4", "6.1", "6.11"] },
    { "id": 5, "tasks": ["6.2", "6.3", "6.4", "6.12", "6.13", "6.14", "9.1", "14.1", "15.1"] },
    { "id": 6, "tasks": ["6.5", "6.6", "9.2", "14.2", "14.3", "14.4", "15.2", "15.3", "15.4", "15.5", "15.6"] },
    { "id": 7, "tasks": ["6.7", "6.8", "6.9", "6.10", "8.1", "8.3", "8.7", "9.3", "9.5", "9.7", "9.27", "13.1", "14.5", "14.6", "14.7", "15.7", "15.8", "15.9", "15.10"] },
    { "id": 8, "tasks": ["8.2", "8.4", "8.5", "8.6", "8.8", "9.4", "9.6", "9.8", "9.9", "9.10", "9.18", "9.28", "13.2", "13.3", "14.8"] },
    { "id": 9, "tasks": ["9.11", "9.12", "9.13", "9.14", "9.19", "9.20", "9.21", "13.4", "13.5"] },
    { "id": 10, "tasks": ["9.15", "9.16", "9.17", "9.22", "9.23", "9.24", "9.25", "9.29", "11.1", "13.6", "13.7", "13.8", "13.9"] },
    { "id": 11, "tasks": ["9.26", "9.30", "9.31", "11.2", "11.3", "11.4", "13.10"] },
    { "id": 12, "tasks": ["11.5", "11.6", "11.7"] },
    { "id": 13, "tasks": ["11.8", "11.9", "11.10", "11.11", "11.12", "16.1"] },
    { "id": 14, "tasks": ["16.2"] },
    { "id": 15, "tasks": ["16.3", "16.4"] }
  ]
}
```
