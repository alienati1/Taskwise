# Design Document

## Overview

Taskwise 是面向小型敏捷研发团队的项目管理后端系统,覆盖需求、故事、任务、工单、测试用例、缺陷、迭代、发布的全链路管理。本设计文档基于 `requirements.md` 的 29 个需求和 `domain-model.md` 的领域模型,给出技术选型、系统架构、组件划分、数据模型摘要、正确性属性与测试策略。

本设计的核心技术难点不在界面或存储本身,而在于一套横切的"状态机 + 责任分配(RACI) + 版本变更 + 审计/归档"规则需要对工单、需求、故事、缺陷等多种对象保持一致的语义。因此架构上把这些规则收敛到少数几个可复用的领域服务(`Status_Engine`、`Change_Service`、`Attachment_Service`、`Notification_Engine`、`Operation_Logger`、`Archive_Job`),业务对象的控制器/服务层只负责编排,不重复实现规则。

### 技术栈选型(设计决策)

需求文档明确"技术栈尚未选定,所有需求与具体技术无关"。设计阶段需要给出一个具体可实施的选型,理由如下:

| 层次 | 选型 | 理由 |
|---|---|---|
| 语言/运行时 | Java 21 + Spring Boot 3.2 | 强类型、成熟的事务管理(`@Transactional`)天然匹配需求中大量"同一事务内完成"的约束(如 1.7/1.9、9.x 的 Status_Log 写入、21.x 的故事变更);生态完整,团队招聘成本低 |
| Web 层 | Spring MVC + Spring Validation | REST API,Bean Validation 承担字段级校验(长度、非空),领域规则校验在服务层完成 |
| 持久化 | Spring Data JPA + Hibernate,数据库 PostgreSQL 15 | PostgreSQL 的 `JSONB` 原生支持满足 `STORY_CHANGE_SNAPSHOT`、`OPERATION_DETAIL` 等 JSON 字段(需求 29)并自带语法校验;`@Version` 字段直接映射乐观锁(需求 1.2/1.3) |
| 迁移 | Flyway | 版本化 DDL,管理按项目复制默认配置所需的种子数据 |
| 权限 | Spring Security(自定义 `PermissionEvaluator`) + JWT | 承载组织管理员(`USER_ADMIN_FLAG`)与项目角色权限点(7 个 `Permission_Code`)两级校验 |
| 异步/事件 | Spring Application Event + 线程池(轻量级)用于站内通知;对接口响应时间敏感的操作日志写入使用独立的异步执行器 | 需求 22.3 要求日志写入不显著增加响应时间,26.1/26.7 要求通知异步且失败不回滚业务;用进程内事件总线即可满足,不引入额外中间件复杂度 |
| 对象存储 | 本地文件系统 / S3 兼容对象存储(MinIO),由 `ATTACHMENT_CONFIG.ATTACHMENT_STORAGE_TYPE` 切换 | 需求 17 要求存储位置可配置且元数据与存储解耦 |
| 定时任务 | Spring `@Scheduled` + 分布式锁(基于数据库行锁或 Redis) | 满足 Archive_Job 每日运行、同组织互斥(需求 23.6) |
| 缓存/幂等辅助 | Redis(可选,用于通知去重窗口、归档任务互斥锁) | 轻量,非强制依赖,单机部署可降级为数据库实现 |
| 测试 | JUnit 5 + jqwik(属性测试) + Testcontainers(PostgreSQL 集成测试) + AssertJ | jqwik 原生支持 Java 的 property-based testing,可配置最少 100 次迭代;Testcontainers 保证迁移脚本和事务行为在真实数据库上验证 |

> 以上选型均为设计阶段决策,requirements.md 不因此修改。

## Architecture

### 分层架构

```mermaid
graph TB
    subgraph "接入层"
        API[REST API Controller]
        AUTH[认证/JWT 过滤器]
    end

    subgraph "应用服务层"
        TicketSvc[Ticket Service]
        ReqSvc[Requirement Service]
        StorySvc[Story Service]
        TaskSvc[Task Service]
        BugSvc[Bug Service]
        TestSvc[TestCase/Report Service]
        ProjectSvc[Project/Sprint/Release Service]
        AdminSvc[Org/User/Role Service]
    end

    subgraph "领域引擎(横切,被上面各 Service 调用)"
        StatusEngine[Status_Engine]
        ChangeSvc[Change_Service]
        AttachSvc[Attachment_Service]
        NotifyEngine[Notification_Engine]
        OpLogger[Operation_Logger]
        ArchiveJob[Archive_Job 定时任务]
        PermEval[权限校验 PermissionEvaluator]
    end

    subgraph "数据访问层"
        Repo[Spring Data Repository]
        DB[(PostgreSQL)]
        Storage[(对象存储/本地文件系统)]
    end

    API --> AUTH --> TicketSvc & ReqSvc & StorySvc & TaskSvc & BugSvc & TestSvc & ProjectSvc & AdminSvc
    TicketSvc & ReqSvc & StorySvc & BugSvc --> StatusEngine
    StorySvc --> ChangeSvc
    ChangeSvc --> StatusEngine
    TicketSvc & ReqSvc & StorySvc & TaskSvc & BugSvc & TestSvc --> AttachSvc
    StatusEngine --> NotifyEngine
    ChangeSvc --> NotifyEngine
    TicketSvc & ReqSvc & StorySvc & TaskSvc & BugSvc & ProjectSvc & AdminSvc --> OpLogger
    TicketSvc & ReqSvc & StorySvc & TaskSvc & BugSvc & TestSvc & ProjectSvc & AdminSvc --> PermEval
    StatusEngine & ChangeSvc & AttachSvc & NotifyEngine & OpLogger --> Repo
    Repo --> DB
    AttachSvc --> Storage
    ArchiveJob --> Repo
```

**分层原则**

- 控制器只做入参校验和 DTO 转换,不包含业务规则。
- 应用服务层按研发对象划分(工单/需求/故事/任务/缺陷/测试/项目基础/组织),负责编排横切引擎并维护对象自身的字段级约束(如 FK 一致性、字段长度)。
- 横切引擎是无状态的领域服务,任何对象只要提供"对象类型 + 对象 ID + 项目 ID"即可复用,避免逐对象重复实现状态机、变更、附件、通知、日志规则(对应需求 19.9、"业务逻辑依赖 Status_Category 而不依赖具体状态码"的设计原则)。
- 所有跨表写入(状态变更 + Status_Log、故事变更的多步操作、成员移出的级联删除、归档批次迁移)都在同一个 `@Transactional` 方法边界内完成,失败整体回滚,满足需求中大量"同一事务内"的约束。

### 请求处理时序:状态流转的典型路径

```mermaid
sequenceDiagram
    actor User
    participant API as StoryController
    participant Svc as StoryService
    participant Perm as PermissionEvaluator
    participant SE as Status_Engine
    participant DB as PostgreSQL
    participant Evt as Spring Event Bus
    participant Notify as Notification_Engine

    User->>API: POST /stories/{id}/transition {toStatus}
    API->>Svc: transition(storyId, toStatus, operator)
    Svc->>Perm: hasPermission(operator, project, PROJECT_EDIT)
    Perm-->>Svc: true/false
    Svc->>SE: execute(STORY, id, from, to, operator)
    SE->>DB: 校验 Status_Transition 是否启用
    SE->>DB: 校验角色限制 / 流转条件(REQUIRE_* )
    SE->>DB: BEGIN TRANSACTION
    SE->>DB: 更新对象状态 + 关闭时间/原因
    SE->>DB: 写入 Status_Log
    SE->>DB: COMMIT
    SE->>Evt: publish(StatusChangedEvent)
    SE-->>Svc: 新状态
    Svc-->>API: 200 OK
    Evt->>Notify: 异步匹配 Notify_Rule 并发送
```

### 异步通知与操作日志

操作日志和通知都不能拖慢主请求,也不能因失败而回滚业务操作,因此采用"同步提交业务事务 → 事务提交后(`TransactionPhase.AFTER_COMMIT`)发布事件 → 异步监听处理"的模式:

```mermaid
graph LR
    Tx[业务事务提交] -->|AFTER_COMMIT| Event[领域事件]
    Event --> OpLog[Operation_Logger 异步写入]
    Event --> Notify[Notification_Engine 异步匹配规则并发送]
    OpLog -.写入失败.-> Alert[告警,不影响已提交的业务]
    Notify -.发送失败.-> Retry[重试,超限后置 FAILED]
```

## Components and Interfaces

### 核心领域引擎

**Status_Engine**(对应需求 6/7/8/12/16/19/20)

```
interface StatusEngine {
    TransitionResult execute(ObjectType type, long objectId, long projectId,
                              String toStatusCode, Operator operator, TransitionInput input);
    boolean canTransition(ObjectType type, long fromStatusId, long toStatusId, Operator operator);
}
```
- 查找 `(PROJECT_ID, STATUS_OBJECT_TYPE, FROM_STATUS_ID, TO_STATUS_ID)` 的启用 `STATUS_TRANSITION` 记录,不存在即拒绝(需求 20.1/20.2)。
- 校验操作人是否具备 `PROJECT_EDIT` 权限及 `STATUS_TRANSITION_ROLE` 限制(需求 20.6-20.8)。
- 依次校验启用的 `STATUS_TRANSITION_RULE`(`REQUIRE_FIELD`、`REQUIRE_RESPONSIBLE`、`REQUIRE_ACCOUNTABLE`、`REQUIRE_CHILDREN_DONE`、`REQUIRE_NO_OPEN_BUG`),任一不满足即拒绝并返回对应错误提示(需求 20.9/20.10/20.14/20.15)。
- 全部通过后,在一个事务内更新对象状态、按 `STATUS_CATEGORY` 处理关闭时间/原因、写入 `STATUS_LOG`(需求 16.1-16.3、20.11-20.13、20.17-20.18)。
- 对工单(6.3-6.5)、需求(7.9-7.10)、故事(8.8-8.9)、缺陷(12.5-12.7)复用同一套"进入/离开 DONE 类别"行为,不在各自 Service 中重复实现。

**Change_Service**(对应需求 21,内部调用 Status_Engine)

```
interface ChangeService {
    void startChange(long storyId, Operator operator);          // READY/IN_PROGRESS/IN_TEST -> CHANGING
    void finishChange(long storyId, String reason, String targetStatus, Operator operator);
    void confirmTaskChange(long taskId, TaskChangeDecision decision, Operator operator);
}
```
- `startChange`:校验当前状态允许发起变更,将活跃任务(`TODO`/`IN_PROGRESS`/`BLOCKED`)置为 `PARENT_CHANGING` 并记录 `TASK_STATUS_BEFORE_CHANGE`,与故事状态流转同事务提交(21.6-21.8)。
- `finishChange`:要求 `reason` 非空;同事务内完成版本 +1、写 `STORY_CHANGE_LOG`、任务转 `CHANGE_PENDING_CONFIRM`、向任务责任人发通知事件(21.9-21.12)。
- `confirmTaskChange`:仅任务 `RESPONSIBLE` 可调用;按决策(恢复原状态 / 故事处于 READY 时落 TODO / 取消)更新任务状态、`TASK_BASE_VERSION`、清空 `TASK_STATUS_BEFORE_CHANGE`(21.17-21.20)。

**Attachment_Service**(对应需求 17/18)

```
interface AttachmentService {
    AttachmentMeta upload(ObjectType usage, byte[] content, String fileName, long projectId, Operator operator);
    void bindMarkdownReferences(ObjectType objType, long objectId, String markdownText);
    String renderForDisplay(String markdownText, Operator viewer);
    void purgeUnbound(); // 定时任务入口
}
```
- 上传时依据当前生效的 `ATTACHMENT_CONFIG` 校验大小、扩展名、按内容识别的 MIME 类型;`INLINE_IMAGE` 额外要求是图片(17.2-17.4)。
- 保存 Markdown 字段时解析 `attachment://ID` 引用并绑定,无效引用(不存在/非 `INLINE_IMAGE`/已绑定他处)整体拒绝(17.8-17.9、18.4-18.5)。
- 渲染时替换为带鉴权下载地址,下载前复核对象访问权限(17.10-17.11、18.6)。
- 清理任务排除被 `STORY_CHANGE_LOG` 引用的图片(17.13)。

**Notification_Engine**(对应需求 25/26)

```
interface NotificationEngine {
    void onDomainEvent(DomainEvent event); // CREATE/STATUS_CHANGE/NOTE/CHANGE
}
```
- 匹配启用规则 → 按对象 RACI 角色解出接收人并去重 → 跨渠道按模板渲染为快照 → 写 `NOTIFY_RECORD` → 异步发送 → 失败重试直至 `NOTIFY_MAX_RETRY_COUNT`。

**Operation_Logger**(对应需求 22)、**Archive_Job**(对应需求 23):均为横切组件,通过 AOP/事件监听拦截所有 Controller 调用,写入前对 `OPERATION_DETAIL` 中的敏感字段脱敏;`Archive_Job` 为每日定时任务,带同组织互斥锁,按批次迁移并写 `ARCHIVE_JOB_LOG`。

### 业务对象服务

工单、需求、故事、任务、缺陷、测试用例/执行记录/报告、项目/迭代/模块/发布/环境、组织/部门/用户/角色/项目成员等服务按领域对象划分,职责是:字段级校验(长度、FK 存在性与项目一致性)、调用 Status_Engine/Change_Service/Attachment_Service 完成横切行为、通过 Repository 持久化。

## Data Models

完整的实体属性、ER 图与枚举见 `domain-model.md` 第 1-3 节,此处只总结设计上需要强调的要点,不重复列出全部字段。

- **通用约定**:普通表统一包含 `CREATED_BY`、`CREATED_TIME`、`UPDATED_BY`、`UPDATED_TIME`、`ROW_VERSION`(乐观锁)、`DELETED_FLAG`(逻辑删除);只追加表(`STATUS_LOG`、`STORY_CHANGE_LOG`、`TEST_CASE_RUN`、`ARCHIVE_JOB_LOG`)只有 `CREATED_BY`、`CREATED_TIME`。`ROW_VERSION` 映射为 JPA `@Version` 字段,乐观锁冲突由 Hibernate 抛出 `OptimisticLockException`,统一转换为"版本冲突"错误。
- **多态关联**(`RACI`、`NOTE`、`OBJECT_TAG`、`STATUS_LOG`、`REQUIREMENT_RELATION`、`ATTACHMENT`)使用"对象类型字符串 + 对象 ID"而非数据库外键,删除/查询由应用层按类型路由到对应仓库,不使用数据库级联。
- **项目隔离**:`REQUIREMENT`、`STORY`、`TASK`、`BUG`、`TEST_CASE`、`TEST_CASE_RUN`、`TEST_REPORT`、`RACI`、`NOTE`、`STATUS_LOG`、`WORKLOG`、`ATTACHMENT` 均冗余 `PROJECT_ID`,用于权限校验和查询过滤,避免每次都经多级 JOIN 才能定位项目。
- **状态可配置对象**(`TICKET`/`REQUIREMENT`/`STORY`/`BUG`)的 `STATUS_ID` 外键指向项目级 `STATUS` 表;`TASK`/`TEST_CASE`/`SPRINT`/`RELEASE`/`TEST_REPORT` 的状态是固定字符串枚举,直接存码值,不建状态表。
- **故事版本与变更**:`STORY.STORY_VERSION` 与 `STORY_CHANGE_LOG(STORY_ID, STORY_VERSION)` 的组合是变更追溯的核心;`TASK.TASK_BASE_VERSION`、`TASK_STATUS_BEFORE_CHANGE` 是任务侧的联动字段。
- **JSON 字段**(`STORY_CHANGE_SNAPSHOT`、`OPERATION_DETAIL`、`ATTACHMENT_COMPRESS_PARAM`、`STATUS_TRANSITION_RULE_PARAM`)映射为 PostgreSQL `JSONB` 列,写入前用 JSON Schema/Jackson 校验语法与大小上限(1 MB),读取时反序列化失败需明确报错而不是静默吞掉。
- **外键可空性**白名单见需求 28 与 `domain-model.md` 2.11,仓库层通过 Bean Validation + 服务层校验双重保证,不在清单内的外键一律 `NOT NULL`。

## Correctness Properties

*属性(Property)是指系统在所有合法执行路径下都应成立的特征或行为——本质上是对系统应该做什么的形式化陈述。属性是人类可读规格与可被机器验证的正确性保证之间的桥梁。*

对需求 1-29 的全部验收标准完成了可测试性预工作分析(prework),并在此基础上做了属性反思(reflection):大量验收标准本质上是同一个通用机制(状态机白名单流转、字符串唯一性校验、RBAC 权限门禁、多态对象的级联软删除、JSON/引用往返一致性)在不同对象上的具体应用。下列属性按机制归并,每条列出其覆盖的全部需求出处,避免逐对象重复列出等价的属性。

### Property 1: 乐观锁更新与冲突拒绝

*For all* 非只追加表的记录与一次更新请求,若提交的 `ROW_VERSION` 等于存储值,更新后 `ROW_VERSION` 恰好加 1 且 `UPDATED_BY`/`UPDATED_TIME` 被刷新;若不等于存储值,更新被拒绝且记录的全部字段(含 `ROW_VERSION`)保持不变。

**Validates: Requirements 1.2, 1.3**

### Property 2: 逻辑删除保留数据且唯一性仅在未删除范围内生效

*For all* 业务记录,删除操作只将 `DELETED_FLAG` 置为已删除、不改变其余字段、不物理清除;对任意已被逻辑删除的名称/编码值,同一唯一性范围内可以再次创建相同的值。

**Validates: Requirements 1.4, 1.5**

### Property 3: 对象删除级联软删除多态关联,且该过程是原子的

*For all* 支持多态关联(RACI、Note、Tag、Attachment)的对象及其任意关联记录集合,逻辑删除该对象会在同一事务内将全部关联记录标记删除;若任一关联标记失败,整个删除回滚,对象与全部关联记录的 `DELETED_FLAG` 保持删除前的值。

**Validates: Requirements 1.7, 1.9**

### Property 4: 只追加表拒绝任何修改与删除

*For all* 只追加表(`STATUS_LOG`、`STORY_CHANGE_LOG`、`TEST_CASE_RUN`、`ARCHIVE_JOB_LOG`)中的记录,修改或删除请求均被拒绝,记录保持不变。

**Validates: Requirements 1.6, 1.8, 11.7**

### Property 5: 作用域内名称/编码唯一性校验

*For all* 具有唯一性约束的命名字段(`ORG_NAME` 全局、`DEP_NAME` 组织内、`USER_ACCOUNT_NAME` 全局、`ROLE_NAME` 组织内、`PROJECT_NAME` 组织内、`MODULE_NAME`/`ENV_NAME` 项目内、`RELEASE_VERSION` 项目内、`TAG_NAME` 项目内大小写敏感、`(PROJECT_ID,STATUS_OBJECT_TYPE,STATUS_CODE)`、`(PROJECT_ID,ENUM_ITEM_FIELD,ENUM_ITEM_CODE)`、`NOTIFY_RULE_NAME`/`NOTIFY_TEMPLATE_NAME` 项目内),在同一作用域内创建或修改为与现有未删除记录完全相同(区分大小写)的值时被拒绝,数据保持不变;不同作用域之间允许重复。

**Validates: Requirements 2.1, 2.8, 3.1, 4.1, 4.2, 5.1, 15.3, 19.1, 24.2, 24.3, 25.1**

### Property 6: 密码只存哈希且从不回显

*For all* 用户记录与任意 API 响应或界面渲染,响应内容不包含明文密码或密码哈希原文。

**Validates: Requirements 2.2**

### Property 7: 停用用户的登录、通知与历史保留

*For all* `USER_ENABLED_FLAG` 为否的用户:登录请求被拒绝且不创建会话;不会成为任何新事件的通知接收人;其历史记录与 RACI 记录保持不变。

**Validates: Requirements 2.4, 2.5, 2.6, 26.11**

### Property 8: 基于权限点的操作门禁(RBAC)

*For all* 需要权限点才能执行的操作(组织级管理操作要求 `USER_ADMIN_FLAG`;项目内操作要求 `Project_Member` 持有对应 `Permission_Code`,如状态/流转/枚举/通知配置要求 `PROJECT_CONFIG`、执行流转要求 `PROJECT_EDIT`、查看日志要求 `LOG_VIEW`),当操作人不具备所需权限时,操作被拒绝、返回权限不足错误、且不改变任何数据;当具备权限时操作按业务规则正常执行。

**Validates: Requirements 2.7, 3.5, 3.6, 19.8, 20.6, 20.7, 22.9, 22.10, 23.2, 24.11, 25.9, 27.3**

### Property 9: 必填字段与外键存在性/项目一致性校验

*For all* 创建或更新请求中声明为必填或要求"同项目"的字段(用户的 `DEP_ID` 在非 EXTERNAL 类型下必填;需求的 `MODULE_ID` 非空时须与需求同项目;故事的 `REQUIREMENT_ID` 必填且须与故事同项目,`SPRINT_ID`/`RELEASE_ID` 非空时须同项目;任务的 `STORY_ID` 必填且须指向存在的故事;缺陷的各可选外键若非空须存在且同项目;RACI 的 `PROJECT_ID` 须与对象所属项目一致),违反任一条时请求被拒绝、返回指明具体字段的错误、且保持原有数据不变;满足时请求被接受。

**Validates: Requirements 2.9, 7.8, 8.1, 8.3, 8.4, 9.1, 9.2, 12.8, 14.5, 28.3**

### Property 10: 外键可空性白名单

*For all* 外键列与写入请求,若该列不在需求 28.1 列出的可空清单内,则该列为 `NULL` 或被省略时请求被拒绝;若该列在清单内,写入 `NULL` 必定被接受且不触发引用存在性校验,写入非 `NULL` 值则按 Property 9 校验引用是否存在。

**Validates: Requirements 28.1, 28.2, 28.4**

### Property 11: 项目成员与 RACI 的唯一性及归属一致性

*For all* `(PROJECT_ID, USER_ID)` 组合,`Project_Member` 中最多一条记录;*for all* 对象的 RACI 分配,`(RACI_OBJECT_TYPE, RACI_OBJECT_ID, USER_ID, RACI_ROLE)` 组合至多一条,且同一对象的 `ACCOUNTABLE` 角色至多一人;分配的用户必须是对象所属项目的成员,否则分配被拒绝且不创建记录。

**Validates: Requirements 3.3, 3.4, 14.2, 14.3, 14.4, 14.7**

### Property 12: 移出项目成员要求先转交未完成责任

*For all* 项目成员与其在该项目内作为 `RESPONSIBLE`/`ACCOUNTABLE` 且 `STATUS_CATEGORY` 不是 `DONE` 的对象集合,若该集合非空且未全部转交,移出请求被拒绝、返回未转交数量、成员的 `Project_Member` 与全部 RACI 记录保持不变;全部转交后,移出操作在同一事务内逻辑删除其余 RACI 记录与 `Project_Member` 记录并写入一条 `Operation_Log`,任一步失败则整体回滚。

**Validates: Requirements 3.7, 3.8, 3.9, 3.10**

### Property 13: 日期区间顺序校验

*For all* 带起止日期的对象(迭代的 `SPRINT_START_DATE`/`SPRINT_END_DATE`,任务的 `TASK_START_DATE`/`TASK_END_DATE`),开始日期晚于结束日期时保存被拒绝且数据不变;开始日期不晚于结束日期(含相等)时允许保存。

**Validates: Requirements 4.3, 9.1, 9.2**

### Property 14: 同时活跃迭代数上限

*For all* 项目与其当前 `ACTIVE` 状态的迭代集合,启动一个新迭代后若 `ACTIVE` 迭代数超过 `SPRINT_MAX_ACTIVE_COUNT`,启动被拒绝且该迭代保持 `PLANNED`;未超过时启动成功并置为 `ACTIVE`。

**Validates: Requirements 4.4, 4.5**

### Property 15: 迭代完成要求处理全部未完成故事

*For all* `ACTIVE` 迭代与其下 `STATUS_CATEGORY` 不是 `DONE` 的故事集合,若该集合非空且存在未处理(未移入其他 `PLANNED` 迭代或未移出)的故事,完成迭代被拒绝、保持 `ACTIVE`、故事归属不变;全部处理完毕后迭代状态置为 `COMPLETED`。

**Validates: Requirements 4.6, 4.7**

### Property 16: 有限状态机的白名单流转(跨对象通用核心属性)

*For all* 带状态的对象类型(迭代、发布、工单、需求、故事、任务、缺陷、测试用例、测试报告)与任意一对"当前状态 → 目标状态",当且仅当存在对应启用的流转规则(固定枚举对象的内置白名单,或可配置对象 `(PROJECT_ID, STATUS_OBJECT_TYPE, FROM_STATUS_ID, TO_STATUS_ID)` 的启用 `Status_Transition` 记录)时,流转被允许;否则流转被拒绝、返回指明流转不被允许的错误、对象状态及关闭时间/原因保持不变、且不写入 `Status_Log`。

**Validates: Requirements 4.8, 4.9, 5.2, 5.3, 6.3, 6.4, 9.3, 9.4, 11.9, 13.3, 13.5, 20.1, 20.2**

### Property 17: 创建项目原子复制默认配置

*For all* 新建项目,创建成功后项目内的状态、流转规则、角色限制、流转条件、枚举项、通知模板应与创建时刻的系统默认配置逐项一致;若复制过程中任一类配置失败,则整个项目创建回滚,不留下项目记录或部分复制的配置。

**Validates: Requirements 4.10, 4.11**

### Property 18: 发布要求故事全部完成(受系统参数控制)

*For all* 发布与 `RELEASE_ID` 指向该发布的故事集合,当 `RELEASE_REQUIRE_STORY_DONE_FLAG` 开启时,仅当集合为空或集合内全部故事处于 `DONE` 类别,`READY → RELEASED` 流转才被允许;否则被拒绝、返回全部未完成故事的 ID 与状态、`RELEASE_STATUS` 保持 `READY`、不写入 `RELEASE_DATE`。

**Validates: Requirements 5.4, 5.5**

### Property 19: 工单发起人与创建人独立

*For all* 工单,`TICKET_REQUESTER_ID` 与 `CREATED_BY` 是两个独立字段,可以取不同的值;发起人不要求是所属项目的 `Project_Member`,保存不因此被拒绝。

**Validates: Requirements 6.1, 6.2**

### Property 20: 状态类别驱动的关闭字段不变量(跨对象通用核心属性)

*For all* 支持关闭时间/原因的对象(工单、需求、故事、缺陷),首次从非 `DONE` 类别进入 `DONE` 类别时在同一次状态变更中写入关闭时间(取变更发生时刻)与关闭原因;之后在 `DONE` 类别内部流转不覆盖已写入的关闭时间/原因;从 `DONE` 类别流转到非 `DONE` 类别时清空两者。该行为与具体状态码无关,只依赖 `STATUS_CATEGORY`。

**Validates: Requirements 6.3, 6.4, 7.9, 7.10, 8.8, 8.9, 12.5, 12.6, 20.11, 20.12, 20.13**

### Property 21: 需求关联的类型限制、唯一性、自环/成环与双向可查

*For all* `REQUIREMENT_RELATION` 记录:`(REQUIREMENT_ID, RELATED_OBJECT_TYPE, RELATED_OBJECT_ID)` 三元组唯一,重复插入被拒绝;当 `RELATED_OBJECT_TYPE` 为 `REQUIREMENT` 时关联类型只能是 `PREDECESSOR`/`SUCCESSOR`/`PARALLEL`,其他对象类型只能是 `RELATED`,违反时不写入任何记录;自关联或任意传递深度形成环的 `PREDECESSOR`/`SUCCESSOR` 关系被拒绝;需求之间的紧前/紧后关系只存一条记录,从任一方查询都能得到该关系及其方向。

**Validates: Requirements 7.3, 7.4, 7.5, 7.6, 7.7**

### Property 22: 故事点数与预估工时互不换算

*For all* 故事,`STORY_POINT` 与 `STORY_ESTIMATE_HOUR` 可同时存在;修改其中一个字段后,另一个字段的值保持不变。

**Validates: Requirements 8.5**

### Property 23: 故事排序只更新被移动项

*For all* 项目内的故事集合与一次排序调整操作,操作后故事按 `STORY_RANK` 升序的相对顺序符合调整意图,且只有被移动的那一个故事的 `STORY_RANK` 发生变化,其余故事的 `STORY_RANK` 保持不变。

**Validates: Requirements 8.6, 8.7**

### Property 24: 任务重新打开仅限责任人且重置联动字段

*For all* 处于 `DONE` 状态的任务,其 `RESPONSIBLE` 发起重新打开时,任务在同一次操作中变为 `IN_PROGRESS`、清空 `TASK_CLOSE_TIME`、将 `TASK_BASE_VERSION` 更新为所属故事当前版本;非 `RESPONSIBLE` 用户发起时请求被拒绝,任务状态、`TASK_CLOSE_TIME`、`TASK_BASE_VERSION` 均保持不变。

**Validates: Requirements 9.5, 9.6**

### Property 25: 任务创建时版本基线与系统态保护

*For all* 新创建的任务,其 `TASK_BASE_VERSION` 等于所属故事创建时刻的 `STORY_VERSION`;*for all* 对 `PARENT_CHANGING`/`CHANGE_PENDING_CONFIRM` 两个系统态的手动设置请求,均被拒绝且任务状态不变。

**Validates: Requirements 9.7, 9.8**

### Property 26: 系统联动状态下任务操作受限(跨操作通用)

*For all* 处于 `PARENT_CHANGING` 或 `CHANGE_PENDING_CONFIRM` 状态的任务,对其发起的开始、完成、工时登记请求均被拒绝、返回指明当前状态的错误、且任务状态与已登记工时保持不变。

**Validates: Requirements 9.9, 10.7**

### Property 27: 工时登记的数值与当日合计约束

*For all* 工时登记或修改请求,`WORKLOG_HOUR` 小于或等于 0 时被拒绝;*for all* 同一用户同一 `WORKLOG_DATE` 的全部工时记录(修改时以新值替换原值计算),若合计超过 24 小时则被拒绝,恰好等于 24 小时则允许;任一情形被拒绝时,原有工时记录与 `TASK_ACTUAL_HOUR` 保持不变。

**Validates: Requirements 10.1, 10.2**

### Property 28: 工时汇总一致性与只读性

*For all* 任务,其 `TASK_ACTUAL_HOUR` 始终等于该任务全部未删除工时记录的 `WORKLOG_HOUR` 之和(无记录时为 0);新增、修改、删除工时记录与该汇总的刷新在同一事务内完成,任一步失败则整体回滚;对 `TASK_ACTUAL_HOUR` 的直接修改请求恒被拒绝。

**Validates: Requirements 10.3, 10.4, 10.5**

### Property 29: 工时记录的编辑权限

*For all* 工时记录的修改或删除请求,仅当操作人是该记录的登记人或拥有 `PROJECT_ADMIN` 权限时被允许;否则被拒绝且记录保持不变。

**Validates: Requirements 10.6**

### Property 30: 测试用例创建归属与步骤编号连续性

*For all* 新创建的测试用例,`STORY_ID` 非空且指向已存在的故事,用例的 `PROJECT_ID` 取该故事所属项目,初始状态为 `DRAFT`;*for all* 某测试用例的步骤集合,`TEST_CASE_STEP_NO` 构成从 1 开始、不重复、逐步加 1 的连续整数序列。

**Validates: Requirements 11.1, 11.2**

### Property 31: 测试用例执行的前置状态与结果取值校验

*For all* 测试用例执行提交,仅当用例状态为 `READY` 且提交的 `TEST_CASE_RUN_RESULT` 属于 `{PASS, FAIL, BLOCKED, SKIPPED}` 时新增一条 `Test_Case_Run`;用例处于 `DRAFT`/`DEPRECATED` 或结果值不在该集合内时,请求被拒绝且不新增记录。

**Validates: Requirements 11.3, 11.4, 11.5**

### Property 32: 缺陷可选外键的自由组合与默认关联故事

*For all* 缺陷记录,`TEST_CASE_RUN_ID`、`STORY_ID`、`ENV_ID`、`SPRINT_ID`、`FOUND_RELEASE_ID`、`RELEASE_ID` 的任意子集可为空,且这些字段之间不做一致性校验,任意合法取值组合均可保存;当缺陷由某条 `Test_Case_Run` 产生且创建请求未指定 `STORY_ID` 时,系统将 `STORY_ID` 设为该执行记录所属用例所属的故事。

**Validates: Requirements 12.1, 12.2, 12.4**

### Property 33: 执行记录与缺陷的引用基数

*For all* `Test_Case_Run` 记录,可以被 0 个或多个缺陷引用;*for all* 缺陷记录,最多引用 1 条 `Test_Case_Run`。

**Validates: Requirements 12.3**

### Property 34: 缺陷关闭原因的必填与长度限制

*For all* 缺陷流转到 `DONE` 类别的请求,若未提供关闭原因或关闭原因长度超过 255 字符,请求被拒绝、缺陷原状态与原字段值保持不变。

**Validates: Requirements 12.7**

### Property 35: 测试报告快照生成后不可变,且发布后整体不可修改

*For all* 测试报告,生成时写入的覆盖率、执行覆盖率、用例数、缺陷数、已解决缺陷数等快照字段,在之后迭代数据发生变化时保持不变;报告状态只能从 `DRAFT` 流转为 `PUBLISHED`,`PUBLISHED` 状态下任何修改请求都被拒绝。

**Validates: Requirements 13.1, 13.2, 13.3, 13.4, 13.5**

### Property 36: 备注与标签的内容校验及打标签唯一性

*For all* 备注提交,`NOTE_BODY` 去除首尾空白后长度必须在 1 到 10000 字符之间,否则被拒绝且不创建备注;*for all* 打标签请求,`(TAG_ID, OBJECT_TAG_OBJECT_TYPE, OBJECT_TAG_OBJECT_ID)` 三元组唯一且标签与对象须属于同一项目、对象类型须在支持范围内,否则被拒绝且不新增记录。

**Validates: Requirements 15.1, 15.2, 15.4, 15.5, 15.6**

### Property 37: 状态流转与 Status_Log 的原子性、码值快照与不可变性(跨对象通用核心属性)

*For all* 状态变更,状态更新与写入一条 `Status_Log`(保存变更前后 `STATUS_CODE` 的快照)在同一事务内完成,二者要么同时提交要么同时回滚;*for all* 已创建的 `STATUS_CODE`,修改请求恒被拒绝;修改状态名称只更新 `STATUS_NAME`,不影响已有 `Status_Log` 的码值快照。

**Validates: Requirements 16.1, 16.2, 16.3, 16.5, 16.6, 20.17, 20.18**

### Property 38: 附件上传校验

*For all* 附件上传请求,若文件大小超过 `ATTACHMENT_MAX_SIZE_MB`、大小为 0、扩展名不在允许清单内、扩展名与按内容识别的类型不一致,或用途为 `INLINE_IMAGE` 而内容不是图片,则上传被拒绝、不保存文件内容、不创建附件记录;全部通过时按配置决定是否压缩与重命名后存储,并记录相对存储根的 `ATTACHMENT_STORAGE_KEY` 与当时生效的 `ATTACHMENT_CONFIG_ID`。

**Validates: Requirements 17.2, 17.3, 17.4, 17.5, 17.6, 17.7, 18.3**

### Property 39: Markdown 内嵌引用的解析绑定与渲染权限(跨字段通用)

*For all* 保存的 Markdown 字段,其中形如 `attachment://ATTACHMENT_ID` 的引用,若指向存在、用途为 `INLINE_IMAGE`、且未绑定到其他对象的附件,保存时在同一事务内将其绑定到当前对象;若引用无效(不存在、非 `INLINE_IMAGE`、已绑定他处),保存被拒绝且对象原有内容与绑定关系保持不变。渲染该字段时替换为带鉴权的下载地址;*for all* 无所属对象访问权限的用户,读取或渲染请求不返回文件内容。

**Validates: Requirements 17.8, 17.9, 17.10, 17.11, 18.4, 18.5, 18.6**

### Property 40: 文本字段原文保存(恒等属性)

*For all* 存为 Markdown 原文的字段提交,保存后读取得到的文本内容与提交内容(不含附件引用绑定产生的记录变化)完全一致,系统不改写文本本身。

**Validates: Requirements 18.1**

### Property 41: 附件清理的保留条件

*For all* 未绑定对象的 `INLINE_IMAGE` 附件,仅当其未绑定时长超过 `ATTACHMENT_UNBOUND_TTL_HOUR` 或已绑定对象但描述不再引用它,且未被任一 `Story_Change_Log` 快照引用时,清理任务才将其删除;被快照引用的附件即使满足前述条件也保留。

**Validates: Requirements 17.12, 17.13**

### Property 42: 附件配置的版本化与生效范围

*For all* 附件配置的修改,系统新增一条记录并设为生效、旧记录保留,同一时刻只有一条生效;修改生效之后开始上传的文件应用新配置,修改前已上传的附件仍可按其记录的 `ATTACHMENT_CONFIG_ID` 读取。

**Validates: Requirements 17.14, 17.15**

### Property 43: 状态配置的初始态与 DONE 态数量不变量

*For all* 项目的每个可配置对象类型(工单、需求、故事、缺陷),任意状态配置的创建或修改之后,该对象类型下初始状态数量恰为 1、启用的 `DONE` 类别状态数量不少于 1;若某次修改会破坏该不变量,修改被拒绝且原有配置保持不变。

**Validates: Requirements 19.2, 19.3**

### Property 44: 状态的停用与删除限制

*For all* 已被至少一个对象使用的状态,删除请求恒被拒绝(仅允许停用);*for all* 初始状态,停用请求恒被拒绝;停用一个被使用的状态前需要用户确认受影响对象数量,用户取消时状态保持启用。

**Validates: Requirements 19.4, 19.5, 19.6**

### Property 45: 流转配置的唯一性、自环与跨类型校验

*For all* 保存的 `Status_Transition` 配置,`(PROJECT_ID, STATUS_OBJECT_TYPE, FROM_STATUS_ID, TO_STATUS_ID)` 唯一、`FROM_STATUS_ID` 不等于 `TO_STATUS_ID`、起点与终点状态都属于该记录的项目与对象类型,违反任一条时保存被拒绝,已有配置保持不变;*for all* 保存后的流转配置集合,同一项目同一对象类型下每个非初始的启用状态至少存在一条以其为终点的启用流转记录,否则保存被拒绝并列出缺少入边的状态。

**Validates: Requirements 20.3, 20.4, 20.5**

### Property 46: 流转条件 REQUIRE_CHILDREN_DONE 与 REQUIRE_NO_OPEN_BUG 的语义

*For all* 配置了 `REQUIRE_CHILDREN_DONE` 的流转,需求检查其全部故事处于 `DONE` 类别、故事检查其全部任务处于 `DONE` 或 `CANCELLED`,没有子对象时视为满足,任一子对象不满足则条件不满足;*for all* 配置了 `REQUIRE_NO_OPEN_BUG` 的流转,检查 `BUG.STORY_ID` 指向该故事的全部缺陷处于 `DONE` 类别,没有关联缺陷时视为满足。

**Validates: Requirements 20.14, 20.15**

### Property 47: 故事版本号只在创建与完成变更时改变

*For all* 故事的生命周期,`STORY_VERSION` 在创建时为 1;此后只有"完成变更"操作使其加 1,其余任何操作(包括 `BACKLOG` 阶段的普通编辑)都不改变 `STORY_VERSION`。

**Validates: Requirements 21.1, 21.2, 21.3**

### Property 48: 故事快照字段的可写窗口

*For all* 故事,首次进入 `READY` 时写入版本 1 的基线快照(`STORY_CHANGE_REASON` 为空);此后处于 `READY` 及以后阶段且不处于 `CHANGING` 时,对快照字段(标题、类型、优先级、描述、点数、预估工时、验收标准)的修改请求恒被拒绝;仅 `CHANGING` 状态下可修改。

**Validates: Requirements 21.4, 21.5**

### Property 49: 变更发起的允许起点与任务级联

*For all* 发起变更的请求,仅当故事当前处于 `READY`、`IN_PROGRESS` 或 `IN_TEST` 时被允许,其余状态(`BACKLOG`/`CHANGING`/`ACCEPTED`/`CLOSED`)下被拒绝且故事与任务状态不变;允许时,在同一事务内将状态为 `TODO`/`IN_PROGRESS`/`BLOCKED` 的任务转为 `PARENT_CHANGING` 并记录其原状态到 `TASK_STATUS_BEFORE_CHANGE`,任一步失败则整体回滚。

**Validates: Requirements 21.6, 21.7, 21.8**

### Property 50: 完成变更的原子多步操作与原因必填

*For all* 完成变更请求,若 `STORY_CHANGE_REASON` 为空则被拒绝、`STORY_VERSION`/故事状态/任务状态保持不变;否则在同一事务内完成版本加 1、写入含原因与全部快照字段的 `Story_Change_Log`、将 `PARENT_CHANGING` 任务转为 `CHANGE_PENDING_CONFIRM`、向这些任务的 `RESPONSIBLE` 发送通知,任一步失败则整体回滚;`(STORY_ID, STORY_VERSION)` 在 `Story_Change_Log` 中恒唯一。

**Validates: Requirements 21.9, 21.10, 21.11, 21.12**

### Property 51: 离开 CHANGING 的目标态限制与提测前置条件

*For all* 离开 `CHANGING` 的流转,目标状态只能是 `READY`、`IN_PROGRESS` 或 `IN_TEST`;*for all* 从 `CHANGING` 转入 `IN_TEST` 的请求,仅当其下全部任务处于 `DONE` 或 `CANCELLED` 时被允许,否则被拒绝且故事保持 `CHANGING`。

**Validates: Requirements 21.13, 21.14, 21.15**

### Property 52: CHANGING 状态下关闭故事的任务级联

*For all* 处于 `CHANGING` 的故事被关闭的操作,其下处于 `PARENT_CHANGING` 的任务在同一事务内转为 `CANCELLED`。

**Validates: Requirements 21.16**

### Property 53: 任务确认变更的三种结果与权限

*For all* 处于 `CHANGE_PENDING_CONFIRM` 的任务,仅其 `RESPONSIBLE` 可发起确认;确认后按决策恢复为 `TASK_STATUS_BEFORE_CHANGE`(若所属故事当前处于 `READY` 则统一落到 `TODO`)或改为 `CANCELLED`,同时将 `TASK_BASE_VERSION` 更新为故事当前版本并清空 `TASK_STATUS_BEFORE_CHANGE`;非 `RESPONSIBLE` 用户发起时请求被拒绝,任务状态与 `TASK_BASE_VERSION` 保持不变。

**Validates: Requirements 21.17, 21.18, 21.19, 21.20**

### Property 54: 任务版本确认标识的判定范围

*For all* 处于 `TODO`/`IN_PROGRESS`/`BLOCKED` 的任务,当且仅当 `TASK_BASE_VERSION` 小于所属故事当前 `STORY_VERSION` 时被标识为"尚未确认最新变更";`DONE`/`CANCELLED` 状态的任务恒不参与该判断。

**Validates: Requirements 21.21, 21.22**

### Property 55: 故事变更不影响测试用例状态

*For all* 故事进入 `CHANGING` 的操作,其下全部测试用例的 `TEST_CASE_STATUS` 保持不变。

**Validates: Requirements 21.23**

### Property 56: 操作日志的敏感字段脱敏与字段级变更记录

*For all* 写入 `OPERATION_DETAIL` 的内容,若原始内容包含密码、令牌或密钥字段,写入后存储内容中不出现其原值(替换为固定掩码);*for all* 对象字段的修改操作,其 `OPERATION_DETAIL` 中记录每个被修改字段的字段名、修改前值与修改后值。

**Validates: Requirements 22.5, 22.7**

### Property 57: 操作日志的类型枚举与必填字段完整性

*For all* 通过后端接口的操作,生成的 `Operation_Log` 记录的 `OPERATION_TYPE` 属于固定集合 `{VIEW, QUERY, CREATE, UPDATE, DELETE, STATUS_CHANGE, ASSIGN, EXPORT, LOGIN, LOGOUT, CONFIG}`,并包含页面标识、对象、结果、耗时、来源 IP、追踪标识;未登录事件允许 `ORG_ID`/`PROJECT_ID`/`OPERATION_OBJECT_TYPE`/`OPERATION_OBJECT_ID` 为空,其余字段仍记录。

**Validates: Requirements 22.1, 22.2, 22.6**

### Property 58: 归档策略取值范围校验

*For all* 归档策略修改请求,非 Admin 提交或 `ARCHIVE_HOT_DAYS` 不在 1 到 3650 的整数范围内时被拒绝,原值保持不变。

**Validates: Requirements 23.1, 23.2**

### Property 59: 归档迁移的总量守恒与幂等

*For all* 一次归档任务运行,迁移前后"热表 + 归档表"中同一条日志记录的总出现次数保持为 1(不丢失、不重复);每批次在同一事务内先写归档表再从热表删除,若某批失败则该批记录仍完整保留在热表且未写入归档表,下次运行从剩余未归档日志继续;同一组织任意时刻至多一个 `RUNNING` 状态的归档任务。

**Validates: Requirements 23.3, 23.4, 23.5, 23.6, 23.7**

### Property 60: 操作日志查询路由与去重排序

*For all* 操作日志查询的时间范围,若完全早于归档分界时间则只查归档表,若跨越分界时间则联合查询热表与归档表并按 `OPERATION_TIME` 倒序返回,结果中不含重复记录。

**Validates: Requirements 23.9, 23.10**

### Property 61: 枚举项编码不可变与业务写入校验

*For all* 项目枚举项,创建后 `ENUM_ITEM_CODE` 不可修改,修改请求被拒绝;*for all* 业务字段写入,提交的码值必须存在于该项目、该字段当前启用的枚举项集合中,否则写入被拒绝且字段原值保持不变。

**Validates: Requirements 24.4, 24.5, 24.3**

### Property 62: 枚举项的停用历史保留、删除保护与最少启用项

*For all* 已被业务数据引用的枚举项,删除请求恒被拒绝(仅允许停用);停用操作只影响后续新选择,已有数据与历史名称显示保持不变;*for all* 项目的某个 `ENUM_ITEM_FIELD`,若一次停用会使该字段下启用项数量变为 0,则该次停用被拒绝。

**Validates: Requirements 24.6, 24.7, 24.8**

### Property 63: 枚举项按 SORT_NO 排序

*For all* 同一项目同一字段下的枚举项集合,显示顺序与优先级高低严格按 `ENUM_ITEM_SORT_NO` 升序排列,数值越小优先级越高,排序只在该字段、该项目范围内独立比较。

**Validates: Requirements 24.9**

### Property 64: 通知规则启用的必需项与对象/渠道一致性校验

*For all* 启用的 `Notify_Rule`,必须同时具备至少一个合法对象(`TICKET`/`REQUIREMENT`/`STORY`/`TASK`/`BUG`)、至少一个场景、至少一个接收责任角色(或开启 `NOTIFY_RULE_REQUESTER_FLAG`)、至少一个渠道,缺失任一项时启用被拒绝;*for all* 规则内的渠道-模板映射,同一渠道至多关联一个模板,且模板的渠道必须与规则中对应渠道一致,否则保存被拒绝。

**Validates: Requirements 25.2, 25.3, 25.4**

### Property 65: 通知场景目标状态码与模板占位符合法性

*For all* `STATUS_CHANGE` 场景配置的 `NOTIFY_EVENT_TO_STATUS`,空字符串表示任意状态,非空值必须是该对象在当前项目中已定义的状态码,否则保存被拒绝;*for all* 通知模板内容,出现不在固定占位符集合内的占位符时保存被拒绝并列出全部非法占位符。

**Validates: Requirements 25.5, 25.7**

### Property 66: Webhook 渠道的必填与密钥不回显

*For all* 渠道为 `WEBHOOK` 的规则配置,`NOTIFY_WEBHOOK_URL` 必填且长度不超过 2048 字符;`NOTIFY_WEBHOOK_SECRET` 加密存储,任意查询结果不返回其明文。

**Validates: Requirements 25.6**

### Property 67: 被引用的通知模板禁止删除

*For all* 被至少一条 `Notify_Rule` 引用的通知模板,删除请求恒被拒绝,模板保留。

**Validates: Requirements 25.8**

### Property 68: 通知触发的去重与单事件单次性

*For all* 一次业务字段保存,只触发一次 `CHANGE` 事件,状态/责任分配/备注/附件的变化不触发 `CHANGE`;故事完成变更触发恰好一次 `CHANGE` 事件;*for all* 一个事件命中的规则集合与对象 RACI,接收人为按角色解出的用户集合去重后的并集,多条规则对同一接收人同一渠道的通知合并为一条;工单发起人若同时在角色接收人列表中,只收到一次通知。

**Validates: Requirements 25.10, 26.2, 26.3, 26.4, 26.5**

### Property 69: 通知记录快照不可变与重试终态

*For all* 已生成的 `Notify_Record`,其保存的主题与正文快照不随模板后续修改而改变;*for all* 发送失败的通知,自动重试次数超过 `NOTIFY_MAX_RETRY_COUNT` 后状态置为 `FAILED` 并保留失败原因,且不改变触发该通知的业务操作结果。

**Validates: Requirements 26.6, 26.7, 26.8**

### Property 70: 站内信已读标记的幂等性

*For all* `IN_APP` 通知记录,标记已读后状态变为 `READ` 并写入读取时间;对已处于 `READ` 状态的记录重复标记已读,读取时间保持首次写入的值不变。

**Validates: Requirements 26.10**

### Property 71: 去重后接收人为空时不生成通知记录

*For all* 事件命中规则但按 Property 68 去重后的接收人集合为空,系统不生成 `Notify_Record`,且不影响触发该事件的业务操作。

**Validates: Requirements 26.12**

### Property 72: 系统参数的范围校验与生效时点

*For all* 系统参数修改请求,提交值的类型不符或超出该参数的取值范围时被拒绝,原值保持不变;修改成功后,新值只对其后发起的操作生效,已完成的操作结果保持不变。

**Validates: Requirements 27.4, 27.5**

### Property 73: JSON 字段的往返一致性与非法输入拒绝

*For all* 合法的 JSON 字段对象(`STORY_CHANGE_SNAPSHOT`、`OPERATION_DETAIL`、`ATTACHMENT_COMPRESS_PARAM`、`STATUS_TRANSITION_RULE_PARAM`),格式化为文本后再解析,得到的对象与原对象在键集合、值、数组元素顺序与值类型上保持等价(不考虑键排列顺序与空白字符差异);*for all* 不合法的 JSON 提交(空字符串、仅空白、语法错误、超过 1 MB),写入被拒绝、原有已存储内容保持不变,并返回指明字段名称与失败原因类别的错误;已存储内容无法解析时,读取返回指明字段名称与失败原因类别的错误,且不修改已存储内容。

**Validates: Requirements 29.1, 29.2, 29.3, 29.4, 29.5, 29.6**

### Property 74: Markdown 内嵌图片引用集合的往返一致性

*For all* 合法的 `attachment://ATTACHMENT_ID` 引用集合,从 Markdown 文本中解析后再格式化回 Markdown 内嵌图片引用文本、再次解析,得到的 `ATTACHMENT_ID` 集合与原集合等价(不考虑出现顺序与重复次数)。

**Validates: Requirements 29.7, 29.8**

## Error Handling

### 错误分类与统一响应结构

所有 REST 接口返回统一的错误结构,包含:错误码(机器可读,如 `CONCURRENT_CONFLICT`、`PERMISSION_DENIED`、`INVALID_TRANSITION`、`VALIDATION_ERROR`、`DUPLICATE_KEY`、`REFERENCE_NOT_FOUND`)、面向用户的提示文本、以及可选的结构化细节(如违规字段名、冲突数量、未完成对象列表)。通过 Spring 的 `@ControllerAdvice` 统一拦截异常并转换,业务代码只抛出领域异常,不直接操作 HTTP 状态码。

| 异常类型 | 典型触发场景 | HTTP 状态 | 处理策略 |
|---|---|---|---|
| `OptimisticLockConflictException` | 需求 1.3,`ROW_VERSION` 不匹配 | 409 | 不修改任何字段,提示版本已被他人修改 |
| `AppendOnlyViolationException` | 需求 1.8、11.7、16.5,修改/删除只追加表或不可变字段 | 400/409 | 拒绝请求,保持原记录 |
| `PermissionDeniedException` | Property 8 覆盖的全部权限校验场景 | 403 | 不执行任何写操作,返回所需权限点 |
| `DuplicateKeyException` | Property 5 覆盖的全部唯一性校验场景 | 409 | 返回冲突字段与已存在值 |
| `InvalidTransitionException` | Property 16/37,状态流转不在白名单内 | 409 | 返回当前状态与目标状态,不写 `Status_Log` |
| `TransitionRuleViolationException` | 需求 20.9/20.10,流转条件未满足 | 409 | 返回未满足条件的名称(取配置的 `ERROR_MSG` 或默认提示) |
| `ReferentialIntegrityException` | Property 9/10,FK 不存在或跨项目 | 400 | 返回具体字段名与原因 |
| `InvalidJsonException` | Property 73,JSON 语法/大小非法 | 400 | 返回字段名与失败原因类别(语法/空/超限) |
| `AttachmentValidationException` | Property 38,附件大小/格式/类型不合规 | 400 | 不保存文件内容,返回具体原因 |
| `ConcurrencyRollbackException` | 需求 1.9/3.10/21.9-21.11/23.5 等多步事务中间失败 | 500/409 | 依赖数据库事务自动回滚,记录告警 |

### 事务与回滚边界

- 领域引擎方法(`StatusEngine.execute`、`ChangeService.finishChange`、`Archive_Job` 单批迁移、成员移出的级联删除)均以 `@Transactional` 包裹,异常会触发 Spring 声明式回滚,保证"要么全部提交要么全部不变"的语义(对应需求 1.9、16.2、20.18、21.11、23.5)。
- 操作日志与通知的写入被设计为事务提交后(`AFTER_COMMIT`)才发生的异步副作用,因此它们的失败天然不会回滚已提交的业务操作(需求 22.4、26.7),但写入失败需要触发独立的告警通道(非功能需求,通过监控/日志聚合实现,不在单元测试范围)。
- 乐观锁冲突、权限不足、唯一性冲突、流转不合法等"用户可纠正"的错误,统一返回 4xx 并附带可操作的提示;系统内部一致性问题(如事务中途基础设施异常)返回 5xx 并记录告警,不向用户暴露内部细节。

### 幂等性与重复提交

- 归档任务、通知重试、附件清理任务均设计为可重复执行而不产生重复效果(Property 59、69);对外部调用方重复提交同一请求(如网络重试导致的重复打标签、重复分配 RACI),依赖 Property 5/11 的唯一性约束天然拒绝重复写入,不需要额外的幂等键机制。

## Testing Strategy

### 双重测试方法

- **单元测试**:覆盖具体场景、边界条件与错误路径,例如"外部用户 `DEP_ID` 为空时允许保存"(需求 2.3)、"验收关闭原因固定写入 `COMPLETED`"(需求 8.9)、"Webhook 渠道每事件一条且 `USER_ID` 为空"(需求 26.9)等不具备"对所有输入成立"性质的具体行为;也用于覆盖组件间的集成点(Controller → Service → Repository 的装配是否正确)。
- **属性测试**:覆盖 Correctness Properties 一节的 74 条属性,验证"对任意合法输入,规则恒成立"。每条属性对应一个独立的 jqwik `@Property` 测试,最少运行 100 次迭代(数值类使用 `@IntRange`/`@LongRange` 约束生成范围,结构类使用自定义 `Arbitrary` 生成领域对象,如随机的状态图、随机的 RACI 分配、随机的 JSON 对象树)。
- 测试标签格式统一为:`// Feature: taskwise-core, Property {编号}: {属性标题}`,便于从测试反查设计文档对应属性。

### 分层测试范围

| 层次 | 工具 | 覆盖内容 |
|---|---|---|
| 纯领域逻辑单元测试/属性测试 | JUnit 5 + jqwik | Status_Engine 的流转判定、Change_Service 的版本/快照计算、工时汇总、JSON/附件引用往返、权限判定、唯一性校验等不依赖数据库 I/O 的纯函数部分(通过内存态的仓库假实现或 Mock 隔离 I/O) |
| 持久化集成测试 | JUnit 5 + Testcontainers(PostgreSQL) | 乐观锁冲突、事务回滚边界、唯一索引约束、JSONB 字段的实际存取、Flyway 迁移脚本正确性 |
| API 集成测试 | Spring Boot Test(`@SpringBootTest` + MockMvc) | 端到端的权限门禁、错误响应结构、跨对象的编排流程(如创建项目后默认配置是否可通过 API 查询到) |
| 定时任务/异步测试 | JUnit 5 + 可控时钟(`Clock` 注入) + Awaitility | 归档任务的批次迁移与互斥锁、通知异步发送与重试退避、操作日志异步写入不阻塞主线程 |

### 对高成本操作的处理

- 对象存储、Webhook 外部调用、邮件发送等具有外部依赖或高延迟的操作,在属性测试中使用 Mock/Fake 实现替代真实 I/O,只验证"调用参数与重试逻辑是否正确",真实连通性由少量(1-3 个)集成测试覆盖(例如需求 17 的实际文件写入、需求 26 的真实邮件发送各保留 1-2 个示例测试即可,不纳入 100 次迭代的属性测试)。
- 需求 22.3(日志写入不显著增加响应时间)属于性能类非功能需求,不适合属性测试,改用基准测试(JMH 或简单的响应时间采样)在 CI 中做阈值告警,不作为正确性测试的硬性门槛。

### 测试数据生成策略

- 领域对象(`Status`、`StatusTransition`、`Raci`、`Story` 及其版本历史等)提供专用的 jqwik `Arbitrary` 构造器,保证生成的测试数据满足基本领域不变量(如项目内对象自动挂载同一 `PROJECT_ID`),避免大量测试因无关的前置校验失败而无法触达被测属性。
- 状态机类属性(Property 16、37、45-46 等)使用随机生成的"状态集合 + 流转边集合"作为输入,既能覆盖合法路径也能覆盖非法路径,验证允许/拒绝的判定与白名单定义完全一致。
