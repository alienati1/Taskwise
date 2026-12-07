# Requirements Document

## Introduction

Taskwise 是面向小型敏捷软件研发团队的项目管理工具,覆盖需求、故事、任务、工单、测试用例、缺陷、迭代和发布。本文档依据 `domain-model.md` 编写,描述 Taskwise 的功能性需求。技术栈尚未选定,所有需求与具体技术无关,不涉及数据库类型、接口协议和界面设计。

核心业务链路:需求拆解为故事,故事拆分为任务;迭代排期和发布只落在故事层;故事下挂测试用例,用例执行失败可产生缺陷;工单通过关联关系对应到需求。责任人统一用 RACI 表达,状态、枚举和通知规则可按项目自定义,故事内容变更可追溯版本并让受影响任务得到确认。

## Glossary

- **Taskwise**: 本文档描述的项目管理系统整体。
- **Org**: 组织(租户),最顶层的租户,拥有部门、项目角色和项目。
- **Dep**: 部门,归属于组织,用户归属于部门。
- **Project_Role**: 项目角色,组织内定义,决定成员在项目内的权限,与 RACI 责任角色无关。
- **Project_Member**: 项目成员记录,表示某用户在某项目内担任某个项目角色,每人每项目一个角色。
- **Permission_Code**: 系统固定的 7 个权限点:`PROJECT_VIEW`、`PROJECT_EDIT`、`PROJECT_DELETE`、`PROJECT_ADMIN`、`PROJECT_CONFIG`、`LOG_VIEW`、`DATA_EXPORT`。
- **Admin**: `USER_ADMIN_FLAG` 为真的组织管理员,可管理部门、角色、用户、项目和系统配置。
- **External_User**: `USER_TYPE` 为 `EXTERNAL` 的用户,如提交工单的客户,不要求是项目成员。
- **Project**: 项目,团队协作的基本范围,研发对象和各类配置按项目隔离。
- **Sprint**: 迭代,固定周期的开发周期,状态为 `PLANNED`、`ACTIVE`、`COMPLETED`、`CANCELLED`。
- **Module**: 模块,项目内的功能分类。
- **Release**: 发布,一次版本发布,状态为 `PLANNED`、`READY`、`RELEASED`、`ROLLED_BACK`、`CANCELLED`。
- **Env**: 环境,发现缺陷所在的环境。
- **Ticket**: 工单,使用方提出的问题或请求。
- **Requirement**: 需求,业务诉求,拆解为故事,不直接排期和发布。
- **Story**: 故事,需求、开发、测试共同关注的核心工作单元,排期和发布落在故事层。
- **Task**: 任务,故事拆分出的具体工作项,状态为固定枚举:`TODO`、`IN_PROGRESS`、`BLOCKED`、`DONE`、`CANCELLED`、`PARENT_CHANGING`、`CHANGE_PENDING_CONFIRM`。
- **Worklog**: 工时记录,用户在某天对某个任务登记的工时。
- **Requirement_Relation**: 需求关联,从需求出发关联到需求、工单、故事或缺陷的关系。
- **Test_Case**: 测试用例,一个用例只属于一个故事,状态为 `DRAFT`、`READY`、`DEPRECATED`。
- **Test_Case_Run**: 用例执行记录,只追加,结果为 `PASS`、`FAIL`、`BLOCKED`、`SKIPPED`。
- **Bug**: 缺陷,测试或线上发现的问题,可关联故事和执行记录。
- **Test_Report**: 测试报告,迭代的测试汇总,状态为 `DRAFT`、`PUBLISHED`。
- **RACI**: 责任分配模型,把用户按责任角色分配到某个研发对象上。
- **RACI_Role**: 责任角色:`RESPONSIBLE`(执行,即处理人)、`ACCOUNTABLE`(负责,最多一人)、`CONSULTED`(咨询)、`INFORMED`(知会)。
- **Note**: 备注,对象上的讨论和说明。
- **Tag**: 项目内的标签,通过 `OBJECT_TAG` 打在多种对象上。
- **Status_Log**: 状态流转记录,只追加,永久保留,不归档。
- **Attachment**: 附件,多态记录,用途 `ATTACHMENT_USAGE` 为 `FILE`(普通附件)或 `INLINE_IMAGE`(Markdown 描述内嵌图片)。
- **Attachment_Config**: 系统级附件配置,包含存储位置、大小限制、文件格式、是否压缩、是否重命名及规则。
- **Attachment_Service**: 负责附件上传、校验、绑定、读取和清理的系统组件。
- **Status**: 状态定义,`TICKET`、`REQUIREMENT`、`STORY`、`BUG` 的项目级可配置状态。
- **Status_Category**: 状态类别,系统固定三类:`NOT_STARTED`、`IN_PROGRESS`、`DONE`。
- **Status_Transition**: 流转规则,白名单语义,没有记录即禁止流转。
- **Transition_Rule**: 流转条件,取值为 `REQUIRE_FIELD`、`REQUIRE_RESPONSIBLE`、`REQUIRE_ACCOUNTABLE`、`REQUIRE_CHILDREN_DONE`、`REQUIRE_NO_OPEN_BUG`。
- **Status_Engine**: 校验并执行状态流转、写入 Status_Log 的系统组件。
- **Story_Version**: 故事版本号,创建时为 1,每次完成变更加 1。
- **Story_Change_Log**: 故事变更记录,保存各版本快照,只追加。
- **Snapshot_Field**: 故事快照字段:标题、类型、优先级、描述、点数、预估工时、验收标准。
- **Change_Service**: 负责故事变更与任务联动的系统组件。
- **Operation_Log**: 操作日志热表,记录用户通过后端接口执行的操作,只追加。
- **Operation_Log_Archive**: 操作日志归档表,永久保留。
- **Operation_Logger**: 后端统一拦截并记录操作日志的系统组件。
- **Archive_Job**: 将超期操作日志从热表迁入归档表的定时任务。
- **Enum_Item**: 项目枚举项,业务分类类枚举(类型、优先级、来源、关闭原因)的项目级自定义取值。
- **Notify_Rule**: 通知规则,定义对象、场景、渠道、模板和接收责任角色。
- **Notify_Template**: 通知模板,带占位符的通知内容格式,每种渠道一份。
- **Notify_Record**: 通知记录,每次发送的结果快照,站内信已读状态也在其中。
- **Notification_Engine**: 匹配通知规则并发送通知的系统组件。
- **Notify_Channel**: 通知渠道:`EMAIL`、`IN_APP`、`WEBHOOK`。
- **Notify_Event**: 通知场景:`CREATE`、`STATUS_CHANGE`、`NOTE`、`CHANGE`。
- **System_Parameter**: 存放在应用配置中的全局取值:`SPRINT_MAX_ACTIVE_COUNT`、`RELEASE_REQUIRE_STORY_DONE_FLAG`、`NOTIFY_MAX_RETRY_COUNT`、`ATTACHMENT_UNBOUND_TTL_HOUR`。
- **Audit_Fields**: 通用审计字段:`CREATED_BY`、`CREATED_TIME`、`UPDATED_BY`、`UPDATED_TIME`、`ROW_VERSION`、`DELETED_FLAG`。
- **Append_Only_Table**: 只追加表,不可修改和删除:`STATUS_LOG`、`STORY_CHANGE_LOG`、`TEST_CASE_RUN`、`ARCHIVE_JOB_LOG`。

## Requirements

### Requirement 1: 通用数据约定

**User Story:** As a 研发团队成员, I want 所有业务数据遵循统一的审计与删除规则, so that 历史数据可追溯且不会被并发操作覆盖。

#### Acceptance Criteria

1. THE Taskwise SHALL 为每条非只追加表的记录维护 Audit_Fields,包括 `CREATED_BY`、`CREATED_TIME`、`UPDATED_BY`、`UPDATED_TIME`、`ROW_VERSION` 和 `DELETED_FLAG`。
2. WHEN 普通表的记录被更新且提交的 `ROW_VERSION` 与存储值一致, THE Taskwise SHALL 保存更新,将 `ROW_VERSION` 加 1,并写入当次操作的 `UPDATED_BY` 和 `UPDATED_TIME`。
3. IF 提交的 `ROW_VERSION` 与存储值不一致, THEN THE Taskwise SHALL 拒绝更新,返回指明版本已被他人修改的并发冲突错误,并保持记录的所有字段(含 `ROW_VERSION`)不变。
4. WHEN 业务表的记录被删除, THE Taskwise SHALL 将该记录的 `DELETED_FLAG` 置为已删除,保留记录的其余字段不变,并且不物理清除该记录。
5. THE Taskwise SHALL 仅在 `DELETED_FLAG` 为未删除的记录范围内校验唯一约束,已逻辑删除的记录不占用唯一键值。
6. THE Taskwise SHALL 对 Append_Only_Table 的记录只保留 `CREATED_BY` 和 `CREATED_TIME`,不含 `UPDATED_BY`、`UPDATED_TIME`、`ROW_VERSION` 和 `DELETED_FLAG`。
7. WHEN 对象被逻辑删除, THE Taskwise SHALL 在同一次操作中将该对象上的多态关联记录(RACI、Note、Tag 关联、Attachment)的 `DELETED_FLAG` 置为已删除。
8. IF 对 Append_Only_Table 的记录发起修改或删除请求, THEN THE Taskwise SHALL 拒绝该请求,返回指明只追加表不可修改或删除的错误,并保持记录不变。
9. IF 对象被逻辑删除时,其任一多态关联记录未能标记删除, THEN THE Taskwise SHALL 回滚本次删除,返回删除失败错误,并保持该对象及其所有关联记录的 `DELETED_FLAG` 不变。

### Requirement 2: 组织、部门与用户管理

**User Story:** As an Admin, I want 管理组织、部门和用户, so that 团队成员和外部用户可以被纳入系统。

#### Acceptance Criteria

1. THE Taskwise SHALL 保证 `ORG_NAME` 在全系统内唯一、同一组织内 `DEP_NAME` 唯一、`USER_ACCOUNT_NAME` 在全系统内唯一,名称比较按字符完全相同且区分大小写判定。
2. THE Taskwise SHALL 仅存储用户密码的哈希值,且在任何界面和接口响应中均不返回明文密码或密码哈希值。
3. WHERE 用户的 `USER_TYPE` 为 `EXTERNAL`, THE Taskwise SHALL 允许 `DEP_ID` 为空。
4. WHILE 用户的 `USER_ENABLED_FLAG` 为否, THE Taskwise SHALL 拒绝该用户的登录请求,并向登录方返回表明账号已停用的错误提示,且不创建登录会话。
5. WHILE 用户的 `USER_ENABLED_FLAG` 为否, THE Taskwise SHALL 不向该用户发送任何新产生的通知。
6. WHEN Admin 停用用户, THE Taskwise SHALL 将该用户的 `USER_ENABLED_FLAG` 置为否,并保留该用户的全部历史记录和 `RACI` 记录,不删除、不修改其内容。
7. IF 非 Admin 用户(`USER_ADMIN_FLAG` 为否)尝试管理部门、项目角色、用户、项目、附件配置或归档策略, THEN THE Taskwise SHALL 拒绝该操作,向操作者返回表明权限不足的错误提示,且不改变任何数据。
8. IF 创建或修改组织、部门或用户时,`ORG_NAME`、同组织内 `DEP_NAME` 或 `USER_ACCOUNT_NAME` 与已有记录重复, THEN THE Taskwise SHALL 拒绝该操作,向操作者返回表明重复字段的错误提示,且保持已有数据不变。
9. IF 创建或修改 `USER_TYPE` 不为 `EXTERNAL` 的用户时 `DEP_ID` 为空, THEN THE Taskwise SHALL 拒绝该操作,向操作者返回表明部门必填的错误提示,且保持已有数据不变。

### Requirement 3: 项目角色与项目成员

**User Story:** As an Admin, I want 按项目授予角色并配置权限点, so that 成员在每个项目内只拥有所需权限。

#### Acceptance Criteria

1. THE Taskwise SHALL 保证同一组织内 `ROLE_NAME` 唯一,并将项目角色定义为组织级、授予为项目级。
2. THE Taskwise SHALL 仅支持 Permission_Code 定义的 7 个权限点(`PROJECT_VIEW`、`PROJECT_EDIT`、`PROJECT_DELETE`、`PROJECT_ADMIN`、`PROJECT_CONFIG`、`LOG_VIEW`、`DATA_EXPORT`),并保证 `(ROLE_ID, ROLE_PERMISSION_CODE)` 唯一。
3. IF 授予角色或配置权限点时使用的值不属于这 7 个权限点,或 `(ROLE_ID, ROLE_PERMISSION_CODE)` 已存在,或 `(PROJECT_ID, USER_ID)` 已存在于 Project_Member,或所授角色与项目不属于同一组织, THEN THE Taskwise SHALL 拒绝该操作,返回指明具体原因的错误提示,并保持已有数据不变。
4. THE Taskwise SHALL 保证 `(PROJECT_ID, USER_ID)` 在 Project_Member 中唯一,即每名用户在每个项目内只有一个项目角色,并要求所授角色与项目属于同一组织。
5. WHEN 用户在项目内执行操作, THE Taskwise SHALL 依据该用户在该项目的项目角色所拥有的权限点校验权限。
6. IF 用户在该项目内没有 Project_Member 记录,或其项目角色不包含执行该操作所需的权限点, THEN THE Taskwise SHALL 拒绝该操作,返回指明权限不足的错误提示,并保持操作涉及的数据不变。
7. WHEN 管理员发起移出项目成员, THE Taskwise SHALL 要求该成员作为 `RESPONSIBLE` 或 `ACCOUNTABLE` 的所有未完成对象均已转交给其他用户。未完成对象指当前状态的 `STATUS_CATEGORY` 不是 `DONE` 的 `TICKET`、`REQUIREMENT`、`STORY`、`TASK`、`BUG`。
8. IF 被移出成员在该项目内仍持有任一未转交的未完成 `RESPONSIBLE` 或 `ACCOUNTABLE` 对象, THEN THE Taskwise SHALL 拒绝移出操作,返回错误提示并列出未转交对象的数量,同时保持该成员的 Project_Member 记录和全部 RACI 记录不变。
9. WHEN 转交完成并移出成员, THE Taskwise SHALL 在同一事务内逻辑删除该成员在该项目内的其余 RACI 记录、逻辑删除其 Project_Member 记录,并写入一条 Operation_Log。
10. IF 逻辑删除 RACI 记录、逻辑删除 Project_Member 记录或写入 Operation_Log 任一步骤失败, THEN THE Taskwise SHALL 回滚该事务内的全部变更,并返回指明移出失败的错误提示。

### Requirement 4: 项目与迭代管理

**User Story:** As a 项目管理员, I want 管理项目、迭代、模块、环境, so that 团队可以按迭代组织工作。

#### Acceptance Criteria

1. WHEN 用户创建或重命名项目、模块、环境, THE Taskwise SHALL 校验名称去除首尾空白后长度为 1 到 100 个字符,并校验 `PROJECT_NAME` 在同一组织内唯一、`MODULE_NAME` 和 `ENV_NAME` 在同一项目内各自唯一。
2. IF 项目、模块或环境的名称为空、超过 100 个字符或与同范围内已有名称重复, THEN THE Taskwise SHALL 拒绝保存,保持原数据不变,并返回指出具体违反规则(为空、超长或重复)的错误提示。
3. WHEN 用户创建或修改迭代, THE Taskwise SHALL 校验 `SPRINT_START_DATE` 不晚于 `SPRINT_END_DATE`(两者相同日期允许),校验不通过时拒绝保存,保持原数据不变,并返回指出日期顺序错误的错误提示。
4. WHEN 迭代被启动, THE Taskwise SHALL 校验该迭代状态为 `PLANNED`,并校验同一项目内处于 `ACTIVE` 的迭代数加 1 后不超过 `SPRINT_MAX_ACTIVE_COUNT`(默认 1,取值为不小于 1 的整数),校验通过后将该迭代状态置为 `ACTIVE`。
5. IF 启动迭代会使同一项目内 `ACTIVE` 迭代数超过 `SPRINT_MAX_ACTIVE_COUNT`, THEN THE Taskwise SHALL 拒绝启动,保持该迭代状态为 `PLANNED`,并返回指出已达到活动迭代数上限的错误提示。
6. WHEN 用户完成一个 `ACTIVE` 迭代且该迭代内存在未处于 `DONE` 类别的故事, THE Taskwise SHALL 要求用户对每个未完成故事选择移入同一项目内另一个 `PLANNED` 迭代,或移出迭代回到无迭代状态(`SPRINT_ID` 置空),全部处理完毕后才将迭代状态置为 `COMPLETED`。
7. IF 用户完成迭代时仍有未完成故事未被处理, THEN THE Taskwise SHALL 拒绝完成,保持迭代状态为 `ACTIVE`、故事归属不变,并返回列出未处理故事数量的错误提示。
8. WHEN 用户取消状态为 `PLANNED` 或 `ACTIVE` 的迭代, THE Taskwise SHALL 将迭代状态置为 `CANCELLED`。
9. IF 迭代状态变更不属于 `PLANNED → ACTIVE`、`ACTIVE → COMPLETED`、`PLANNED → CANCELLED`、`ACTIVE → CANCELLED` 之一(包括对 `COMPLETED` 或 `CANCELLED` 迭代的任何状态变更), THEN THE Taskwise SHALL 拒绝变更,保持原状态不变,并返回指出当前状态不允许该操作的错误提示。
10. WHEN 创建项目, THE Taskwise SHALL 在同一事务内将系统默认的状态、流转规则、角色限制、流转条件、枚举项和通知模板各复制一份到该项目,复制后的内容与创建时刻的系统默认配置逐项一致。
11. IF 创建项目时任一类默认配置复制失败, THEN THE Taskwise SHALL 回滚整个项目创建,不留下项目及部分复制的配置,并返回指出创建失败的错误提示。

### Requirement 5: 发布管理

**User Story:** As a 发布负责人, I want 管理版本发布并汇总交付的故事, so that 每次发布的内容清晰可控。

#### Acceptance Criteria

1. IF 在同一项目内创建或修改发布时,`RELEASE_VERSION` 与该项目内另一条发布的 `RELEASE_VERSION` 完全相同(区分大小写、不忽略首尾空格), THEN THE Taskwise SHALL 拒绝该操作,返回指明版本号重复的错误提示,并保持原有发布数据不变。
2. WHEN 发布负责人对发布执行状态流转, THE Taskwise SHALL 仅允许以下流转:`PLANNED → READY`、`READY → RELEASED`、`RELEASED → ROLLED_BACK`、`PLANNED → CANCELLED`、`READY → CANCELLED`,并在流转成功后更新 `RELEASE_STATUS`。
3. IF 请求的状态流转不在第 2 条列出的范围内(包括从 `ROLLED_BACK` 或 `CANCELLED` 再流转,以及 `RELEASED → CANCELLED`), THEN THE Taskwise SHALL 拒绝流转,返回指明当前状态不允许该流转的错误提示,并保持 `RELEASE_STATUS` 不变。
4. WHERE `RELEASE_REQUIRE_STORY_DONE_FLAG` 开启, WHEN 发布负责人将发布由 `READY` 流转为 `RELEASED`, THE Taskwise SHALL 检查 `RELEASE_ID` 指向该发布的全部故事是否均处于 `DONE` 类别,全部满足(包括该发布下没有故事的情况)时才允许流转。
5. IF `RELEASE_REQUIRE_STORY_DONE_FLAG` 开启且 `RELEASE_ID` 指向该发布的故事中存在未处于 `DONE` 类别的故事, THEN THE Taskwise SHALL 拒绝发布,返回错误提示并列出全部未完成故事的 `STORY_ID` 与当前状态,同时保持 `RELEASE_STATUS` 为 `READY`、不写入 `RELEASE_DATE`。

### Requirement 6: 工单管理

**User Story:** As a 项目成员, I want 管理使用方提出的工单, so that 问题和请求得到跟踪和处理。

#### Acceptance Criteria

1. THE Taskwise SHALL 允许工单的 `TICKET_REQUESTER_ID` 指向 `USER` 表中的任一用户,包括未在该工单所属项目的 `PROJECT_MEMBER` 中的外部用户,且保存工单时不因该用户不是项目成员而拒绝。
2. THE Taskwise SHALL 将发起方 `TICKET_REQUESTER_ID`(工单的提出方)与创建者 `CREATED_BY`(录入该工单的用户)存为两个独立字段,且允许两者取值不同。
3. WHEN 工单从非 `DONE` 类别的状态进入 `DONE` 类别, THE Status_Engine SHALL 在同一事务中将 `TICKET_CLOSE_TIME` 写为当前时间,并将 `TICKET_CLOSE_REASON` 写为本次操作指定的关闭原因枚举值。
4. WHEN 工单从 `DONE` 类别的状态离开到非 `DONE` 类别的状态, THE Status_Engine SHALL 在同一事务中将 `TICKET_CLOSE_TIME` 和 `TICKET_CLOSE_REASON` 置为空。
5. IF 写入 `TICKET_CLOSE_TIME` 或 `TICKET_CLOSE_REASON` 失败, THEN THE Status_Engine SHALL 拒绝本次状态变更,向操作者返回指示状态变更失败的错误,并保持工单原状态和原关闭字段值不变。
6. THE Taskwise SHALL 通过 `REQUIREMENT_RELATION` 表达工单与需求的关联(`RELATED_OBJECT_TYPE` 为 `TICKET`,关联类型为 `RELATED`),且工单实体不含 `REQUIREMENT_ID` 字段。

### Requirement 7: 需求管理与需求关联

**User Story:** As a 产品经理, I want 管理需求及其与其他对象的关联, so that 业务诉求可以拆解并被追踪。

#### Acceptance Criteria

1. THE Taskwise SHALL 允许需求的 `MODULE_ID` 为空。
2. THE Taskwise SHALL 不在需求上存放 `SPRINT_ID` 和 `RELEASE_ID`。
3. IF 新增的 Requirement_Relation 与已有记录的 `(REQUIREMENT_ID, RELATED_OBJECT_TYPE, RELATED_OBJECT_ID)` 三元组完全相同, THEN THE Taskwise SHALL 拒绝该操作,保留已有记录不变,并返回表明关联重复的错误。
4. WHEN 关联对象类型为 `REQUIREMENT`, THE Taskwise SHALL 仅接受关联类型 `PREDECESSOR`、`SUCCESSOR`、`PARALLEL`,并对其他关联类型拒绝该操作且不写入任何记录,同时返回表明关联类型不合法的错误。
5. WHEN 关联对象类型为工单、故事或缺陷, THE Taskwise SHALL 仅接受关联类型 `RELATED`,并对其他关联类型拒绝该操作且不写入任何记录,同时返回表明关联类型不合法的错误。
6. IF 关联操作使需求关联到其自身(`REQUIREMENT_ID` 与 `RELATED_OBJECT_ID` 相同且对象类型为 `REQUIREMENT`),或使 `PREDECESSOR`/`SUCCESSOR` 关系在任意传递深度上形成环, THEN THE Taskwise SHALL 拒绝该操作,保持已有关联不变,并返回表明自关联或成环的错误。
7. WHEN 创建需求之间的 `PREDECESSOR` 或 `SUCCESSOR` 关联, THE Taskwise SHALL 对每一对需求仅存储一条记录,并使从关联双方任一需求查询该关系时均能得到该关系及其对应方向。
8. IF `MODULE_ID` 非空且该模块所属项目与需求的 `PROJECT_ID` 不一致, THEN THE Taskwise SHALL 拒绝保存该需求,保持需求原数据不变,并返回表明模块与项目不一致的错误。
9. WHEN 需求首次进入 `DONE` 类别且 `REQUIREMENT_CLOSE_TIME` 为空, THE Status_Engine SHALL 在同一次状态变更中写入 `REQUIREMENT_CLOSE_TIME`(取状态变更发生时刻)和 `REQUIREMENT_CLOSE_REASON`;若写入失败,则状态变更一并回滚并返回错误。
10. WHEN 需求再次进入 `DONE` 类别且 `REQUIREMENT_CLOSE_TIME` 已有值, THE Status_Engine SHALL 保持已有的 `REQUIREMENT_CLOSE_TIME` 和 `REQUIREMENT_CLOSE_REASON` 不变。

### Requirement 8: 故事管理

**User Story:** As a 研发团队成员, I want 管理故事的排期、发布和排序, so that 需求、开发、测试围绕同一个工作单元协作。

#### Acceptance Criteria

1. THE Taskwise SHALL 要求每个故事的 `REQUIREMENT_ID` 非空,且所引用的需求存在并与故事的 `PROJECT_ID` 属于同一项目。
2. THE Taskwise SHALL 允许故事的 `SPRINT_ID` 和 `RELEASE_ID` 为空。
3. IF 故事的 `REQUIREMENT_ID` 为空、引用的需求不存在或所属项目与 `PROJECT_ID` 不一致, THEN THE Taskwise SHALL 拒绝保存该故事,保持故事原有数据不变,并向用户返回指明具体字段和原因的错误提示。
4. IF 故事的 `SPRINT_ID` 或 `RELEASE_ID` 非空且其所属项目与故事的 `PROJECT_ID` 不一致, THEN THE Taskwise SHALL 拒绝保存该故事,保持故事原有数据不变,并向用户返回指明不一致字段的错误提示。
5. THE Taskwise SHALL 允许 `STORY_POINT` 与 `STORY_ESTIMATE_HOUR` 同时存在,且不在两者之间做任何自动换算,修改其中一个字段不改变另一个字段的值。
6. THE Taskwise SHALL 以整数 `STORY_RANK` 在同一 `PROJECT_ID` 范围内排序故事,`STORY_RANK` 值越小排序越靠前。
7. WHEN 用户调整故事顺序, THE Taskwise SHALL 仅更新被移动的那一个故事的 `STORY_RANK`,其他故事的 `STORY_RANK` 保持不变。
8. WHEN 故事首次进入 `DONE` 类别, THE Status_Engine SHALL 在同一事务内写入 `STORY_CLOSE_TIME`(取当前系统时间)和 `STORY_CLOSE_REASON`,且故事之后再次进入 `DONE` 类别时不覆盖已写入的 `STORY_CLOSE_TIME` 和 `STORY_CLOSE_REASON`。
9. WHEN 故事通过 `IN_TEST → ACCEPTED` 流转完成验收, THE Status_Engine SHALL 将 `STORY_CLOSE_REASON` 写为 `COMPLETED`,且该流转不要求用户填写关闭原因。

### Requirement 9: 任务管理与固定状态流转

**User Story:** As a 开发人员, I want 管理故事下的任务及其状态, so that 工作进度可见且可控。

#### Acceptance Criteria

1. WHEN 用户创建或保存任务, THE Taskwise SHALL 校验 `STORY_ID` 非空且指向一个已存在的故事、开始日期不晚于结束日期(两者相等时视为有效)。
2. IF 任务的 `STORY_ID` 为空或指向的故事不存在,或开始日期晚于结束日期, THEN THE Taskwise SHALL 拒绝该创建或保存操作、返回指明失败字段的错误提示,并保持任务原有数据不变。
3. WHEN 用户请求变更任务状态, THE Taskwise SHALL 仅允许以下流转:`TODO → IN_PROGRESS`、`IN_PROGRESS → DONE`、`IN_PROGRESS → BLOCKED`、`BLOCKED → IN_PROGRESS`、`TODO → CANCELLED`、`IN_PROGRESS → CANCELLED`、`BLOCKED → CANCELLED`,并在变更成功后返回新状态。
4. IF 用户请求的状态流转不在第 3 条允许列表内(包括从 `DONE` 或 `CANCELLED` 发起的流转,第 5 条的重新打开除外), THEN THE Taskwise SHALL 拒绝该请求、返回指明当前状态与目标状态的错误提示,并保持任务状态不变。
5. WHEN 责任人重新打开状态为 `DONE` 的任务, THE Taskwise SHALL 在同一次操作中将任务状态改为 `IN_PROGRESS`、清空 `TASK_CLOSE_TIME`,并把 `TASK_BASE_VERSION` 更新为所属故事当前的 Story_Version。
6. IF 非责任人请求重新打开 `DONE` 任务, THEN THE Taskwise SHALL 拒绝该请求、返回指明权限不足的错误提示,并保持任务状态、`TASK_CLOSE_TIME` 与 `TASK_BASE_VERSION` 不变。
7. WHEN 任务创建成功, THE Taskwise SHALL 将 `TASK_BASE_VERSION` 设为所属故事当前的 Story_Version。
8. IF 用户手动设置任务状态为 `PARENT_CHANGING` 或 `CHANGE_PENDING_CONFIRM`, THEN THE Taskwise SHALL 拒绝该操作、返回指明这两种状态仅由系统设置的错误提示,并保持任务状态不变。
9. WHILE 任务处于 `PARENT_CHANGING` 或 `CHANGE_PENDING_CONFIRM`, THE Taskwise SHALL 拒绝对该任务的开始、完成和工时登记操作,返回指明任务当前状态的错误提示,并保持任务状态与已登记工时不变。

### Requirement 10: 工时记录

**User Story:** As a 开发人员, I want 登记任务工时, so that 任务的实际工时可以被汇总。

#### Acceptance Criteria

1. IF 登记或修改工时记录时 `WORKLOG_HOUR` 小于或等于 0, THEN THE Taskwise SHALL 拒绝该次登记或修改,返回指明工时必须大于 0 的错误提示,并保持原有工时记录和 `TASK_ACTUAL_HOUR` 不变。
2. IF 登记或修改工时记录后,同一用户在同一 `WORKLOG_DATE` 的全部工时记录(修改时以新值替换原值计算)合计会超过 24 小时, THEN THE Taskwise SHALL 拒绝该次登记或修改,返回指明当日工时合计超限的错误提示,并保持原有工时记录和 `TASK_ACTUAL_HOUR` 不变。合计恰好等于 24 小时时允许登记。
3. WHEN 工时记录被新增、修改或删除, THE Taskwise SHALL 在同一事务内将该任务的 `TASK_ACTUAL_HOUR` 重新汇总为该任务全部工时记录的 `WORKLOG_HOUR` 之和,任务无工时记录时汇总值为 0。
4. IF 汇总 `TASK_ACTUAL_HOUR` 失败, THEN THE Taskwise SHALL 回滚本次工时记录的新增、修改或删除,并返回指明操作失败的错误提示。
5. IF 用户请求直接修改 `TASK_ACTUAL_HOUR`, THEN THE Taskwise SHALL 拒绝该请求,返回指明该字段为只读汇总值的错误提示,并保持 `TASK_ACTUAL_HOUR` 不变。
6. IF 用户修改或删除工时记录,且该用户既不是该记录的登记人,也不拥有 `PROJECT_ADMIN` 权限, THEN THE Taskwise SHALL 拒绝该次修改或删除,返回指明权限不足的错误提示,并保持该工时记录不变。
7. IF 登记工时的任务状态为 `PARENT_CHANGING` 或 `CHANGE_PENDING_CONFIRM`, THEN THE Taskwise SHALL 拒绝该次登记,返回指明任务当前状态不允许登记工时的错误提示,并保持 `TASK_ACTUAL_HOUR` 不变。

### Requirement 11: 测试用例与执行记录

**User Story:** As a 测试人员, I want 管理测试用例并记录执行结果, so that 故事的质量可以被验证。

#### Acceptance Criteria

1. WHEN 用户创建测试用例, THE Taskwise SHALL 要求该用例关联且仅关联一个已存在的故事(`STORY_ID` 非空),并将用例的 `PROJECT_ID` 设为该故事所属项目,初始状态为 `DRAFT`。
2. THE Taskwise SHALL 保证同一测试用例内 `(TEST_CASE_ID, TEST_CASE_STEP_NO)` 唯一,且 `TEST_CASE_STEP_NO` 为从 1 开始、每步加 1 的连续整数。
3. WHEN 用户执行状态为 `READY` 的测试用例并提交结果, THE Taskwise SHALL 新增一条 Test_Case_Run。该记录包含 `TEST_CASE_RUN_RESULT`(取值为 `PASS`、`FAIL`、`BLOCKED`、`SKIPPED` 之一)、执行人 `TEST_CASE_RUNNER_ID`(取当前用户)和执行时间 `TEST_CASE_RUN_TIME`。
4. IF 用例状态为 `DRAFT` 或 `DEPRECATED`, THEN THE Taskwise SHALL 拒绝执行,返回说明用例状态不可执行的错误提示,且不新增 Test_Case_Run。
5. IF 提交的 `TEST_CASE_RUN_RESULT` 不是 `PASS`、`FAIL`、`BLOCKED`、`SKIPPED` 之一, THEN THE Taskwise SHALL 拒绝提交,返回说明结果取值无效的错误提示,且不新增 Test_Case_Run。
6. WHEN 测试用例被废弃, THE Taskwise SHALL 将用例状态置为 `DEPRECATED`,不删除该用例及其步骤,并保留其全部历史 Test_Case_Run,这些记录仍可查询。
7. THE Taskwise SHALL 对 Test_Case_Run 只允许新增,拒绝对其任何字段的修改和删除请求,并保持原记录不变。
8. THE Taskwise SHALL 允许 Test_Case_Run 的 `SPRINT_ID` 为空,表示不在迭代内执行。
9. THE Taskwise SHALL 仅允许测试用例状态按 `DRAFT → READY → DEPRECATED` 单向流转,不允许跳过 `READY`、回退或从 `DEPRECATED` 恢复,并拒绝其他状态变更请求且保持原状态不变。

### Requirement 12: 缺陷管理

**User Story:** As a 测试人员, I want 记录并跟踪缺陷, so that 问题被修复并验证关闭。

#### Acceptance Criteria

1. THE Taskwise SHALL 允许 `TEST_CASE_RUN_ID`、`STORY_ID`、`ENV_ID`、`SPRINT_ID`、`FOUND_RELEASE_ID`、`RELEASE_ID` 中任意一个或多个为空,且缺陷在这些字段为空时仍可成功保存。
2. WHEN 缺陷由某条 Test_Case_Run 产生且创建请求未指定 `STORY_ID`, THE Taskwise SHALL 将 `STORY_ID` 设为该 Test_Case_Run 所属用例所属的故事,并允许用户在创建时和创建后修改或清空该值。
3. THE Taskwise SHALL 允许同一条 Test_Case_Run 被 0 个或多个缺陷引用,且不限制引用数量;每个缺陷最多引用 1 条 Test_Case_Run。
4. THE Taskwise SHALL 将 `BUG.SPRINT_ID` 作为计划修复迭代、`BUG.RELEASE_ID` 作为计划修复版本、`FOUND_RELEASE_ID` 作为发现版本,并且不校验三者之间是否一致,任意取值组合均可保存。
5. WHEN 缺陷从非 `DONE` 类别的状态流转到 `DONE` 类别的状态, THE Status_Engine SHALL 将 `BUG_CLOSE_TIME` 写为流转发生时的服务器时间,并将 `BUG_CLOSE_REASON` 写为该次流转提交的关闭原因。
6. WHEN 缺陷从 `DONE` 类别的状态流转到非 `DONE` 类别的状态, THE Status_Engine SHALL 将 `BUG_CLOSE_TIME` 和 `BUG_CLOSE_REASON` 置为空。
7. IF 缺陷流转到 `DONE` 类别时未提供关闭原因,或关闭原因长度超过 255 个字符, THEN THE Status_Engine SHALL 拒绝该次流转,保持缺陷原状态和原字段值不变,并向用户返回指明关闭原因缺失或超长的错误提示。
8. IF 保存缺陷时 `TEST_CASE_RUN_ID`、`STORY_ID`、`ENV_ID`、`SPRINT_ID`、`FOUND_RELEASE_ID` 或 `RELEASE_ID` 引用了不存在的对象,或引用对象所属项目与缺陷的 `PROJECT_ID` 不一致, THEN THE Taskwise SHALL 拒绝保存,不创建或修改缺陷记录,并向用户返回指明具体无效字段的错误提示。

### Requirement 13: 测试报告

**User Story:** As a 测试负责人, I want 按迭代生成测试报告, so that 迭代的测试情况有可追溯的汇总。

#### Acceptance Criteria

1. WHEN 测试负责人为某个迭代生成测试报告, THE Taskwise SHALL 创建一份状态为 `DRAFT`、关联该迭代的测试报告,并将生成时刻的用例覆盖率(`TEST_REPORT_COVERAGE`)、用例执行覆盖率(`TEST_REPORT_RUN_COVERAGE`)、用例数(`TEST_CASE_COUNT`)、缺陷数(`BUG_COUNT`)和已解决缺陷数(`BUG_SOLVED`)作为快照写入报告。
2. WHEN 测试报告生成之后迭代的用例、执行记录或缺陷数据发生变化, THE Taskwise SHALL 保持该报告中已写入的快照数值不变。
3. WHEN 测试负责人发布状态为 `DRAFT` 的测试报告, THE Taskwise SHALL 将该报告状态变更为 `PUBLISHED`。
4. IF 测试报告状态为 `PUBLISHED` 且收到对该报告的修改请求, THEN THE Taskwise SHALL 拒绝该请求,保持报告内容和状态不变,并返回指明已发布报告不可修改的错误提示。
5. IF 收到的测试报告状态变更不是 `DRAFT → PUBLISHED`(包括将 `PUBLISHED` 改回 `DRAFT`), THEN THE Taskwise SHALL 拒绝该变更,保持报告状态不变,并返回指明该状态流转不被允许的错误提示。

### Requirement 14: RACI 责任分配

**User Story:** As a 项目成员, I want 用 RACI 统一表达对象责任人, so that 处理人和负责人清晰且可用于通知。

#### Acceptance Criteria

1. THE Taskwise SHALL 对工单、需求、故事、任务、缺陷使用 RACI 表达责任人,而不设单独的处理人字段。
2. WHEN 为对象分配责任人, THE Taskwise SHALL 保证 `(RACI_OBJECT_TYPE, RACI_OBJECT_ID, USER_ID, RACI_ROLE)` 唯一,并允许同一用户在同一对象上兼任 `RESPONSIBLE`、`ACCOUNTABLE`、`CONSULTED`、`INFORMED` 中的一个或多个角色。
3. IF 对象已存在一个 `ACCOUNTABLE` 用户且再次为该对象分配另一个 `ACCOUNTABLE` 用户, THEN THE Taskwise SHALL 拒绝该分配,返回指明"每个对象最多一个 ACCOUNTABLE"的错误提示,并保持该对象现有 RACI 记录不变。
4. IF 被分配的用户不是对象所属项目的成员, THEN THE Taskwise SHALL 拒绝该分配,返回指明"用户不属于该项目"的错误提示,并且不创建任何 RACI 记录。
5. IF RACI 记录的 `PROJECT_ID` 与对象所属项目的 ID 不一致, THEN THE Taskwise SHALL 拒绝保存该记录,返回指明"项目不一致"的错误提示,并保持现有数据不变。
6. IF 流转配置了 `REQUIRE_RESPONSIBLE` 条件且目标对象没有任何 `RESPONSIBLE` 用户, THEN THE Status_Engine SHALL 拒绝该流转,返回指明"缺少 RESPONSIBLE"的错误提示,并保持对象原状态不变。
7. IF 用户重复提交与已有记录相同的 `(RACI_OBJECT_TYPE, RACI_OBJECT_ID, USER_ID, RACI_ROLE)` 分配, THEN THE Taskwise SHALL 拒绝该分配,返回指明"记录已存在"的错误提示,并保持现有记录不变。

### Requirement 15: 备注与标签

**User Story:** As a 项目成员, I want 在对象上添加备注和标签, so that 讨论和分类信息可以沉淀。

#### Acceptance Criteria

1. WHEN 用户在工单、需求、故事、任务、缺陷或测试用例上新增备注,且 `NOTE_BODY` 去除首尾空白后的长度为 1 至 10000 个字符, THE Taskwise SHALL 创建该备注,以 Markdown 文本保存 `NOTE_BODY`,以该用户作为 `CREATED_BY`,并将 `PROJECT_ID` 记录为该对象所属项目。
2. IF 新增备注时 `NOTE_BODY` 去除首尾空白后为空,或长度超过 10000 个字符, THEN THE Taskwise SHALL 拒绝新增,返回指明 `NOTE_BODY` 不合法的错误提示,且不创建备注、不改变该对象已有备注。
3. IF 用户创建标签或修改标签名称时,`TAG_NAME` 去除首尾空白后为空、长度超过 50 个字符,或与同一项目内已有标签的 `TAG_NAME` 完全相同(区分大小写), THEN THE Taskwise SHALL 拒绝该操作,返回指明 `TAG_NAME` 不合法或重复的错误提示,且不保存任何变更;不同项目之间允许存在相同的 `TAG_NAME`。
4. WHEN 用户将标签打在工单、需求、故事、任务、缺陷或测试用例上,且标签与该对象属于同一项目, THE Taskwise SHALL 创建一条 `OBJECT_TAG` 记录,关联该标签与该对象。
5. IF 用户打标签时 `(TAG_ID, OBJECT_TAG_OBJECT_TYPE, OBJECT_TAG_OBJECT_ID)` 已存在, THEN THE Taskwise SHALL 拒绝重复打标,返回指明该标签已打在该对象上的错误提示,且不新增 `OBJECT_TAG` 记录。
6. IF 用户打标签时,对象类型不是工单、需求、故事、任务、缺陷或测试用例之一,或标签与对象不属于同一项目, THEN THE Taskwise SHALL 拒绝该操作,返回指明对象类型不支持或标签与对象不在同一项目的错误提示,且不新增 `OBJECT_TAG` 记录。

### Requirement 16: 状态流转记录

**User Story:** As a 项目成员, I want 每次状态变化都有永久记录, so that 对象的状态历史可以追溯。

#### Acceptance Criteria

1. WHEN 工单、需求、故事、任务、缺陷或测试用例的状态变化, THE Status_Engine SHALL 在与该状态变更相同的事务内写入一条 Status_Log,且 Status_Log 写入与状态变更要么同时提交,要么同时回滚。
2. IF Status_Log 写入失败, THEN THE Status_Engine SHALL 回滚本次状态变更,保持对象原状态不变,并向调用方返回指示状态变更失败的错误。
3. WHEN Status_Engine 写入 Status_Log, THE Taskwise SHALL 在该 Status_Log 中以状态码快照保存 `STATUS_LOG_FROM_CODE` 和 `STATUS_LOG_TO_CODE`,其值分别等于变更前和变更后的 `STATUS_CODE`。
4. THE Taskwise SHALL 永久保留 Status_Log,不对其执行归档、自动清理或删除。
5. IF 用户或系统尝试修改已创建的 `STATUS_CODE`, THEN THE Taskwise SHALL 拒绝该修改,保持原 `STATUS_CODE` 不变,并返回指示 `STATUS_CODE` 不可修改的错误。
6. WHEN 用户修改状态名称, THE Taskwise SHALL 仅更新 `STATUS_NAME`,且不改变已有 Status_Log 中的 `STATUS_LOG_FROM_CODE` 和 `STATUS_LOG_TO_CODE`。

### Requirement 17: 附件与内嵌图片

**User Story:** As a 项目成员, I want 在对象上上传附件并在 Markdown 描述中粘贴图片, so that 文件和图片随对象一起保存。

#### Acceptance Criteria

1. THE Attachment_Service SHALL 支持在工单、需求、故事、任务、缺陷、测试用例、用例执行记录、测试报告和备注上绑定附件。
2. WHEN 附件被上传, THE Attachment_Service SHALL 依据当前生效的 Attachment_Config 校验文件大小、扩展名和按文件内容识别的内容类型(扩展名与识别出的内容类型不一致时视为校验失败)。
3. IF 文件大小超过 `ATTACHMENT_MAX_SIZE_MB`、文件大小为 0 字节、扩展名(不区分大小写)不在 `ATTACHMENT_ALLOWED_EXTENSIONS` 内,或扩展名与按内容识别的类型不一致, THEN THE Attachment_Service SHALL 拒绝上传、返回指明具体失败原因(大小超限、空文件、扩展名不允许或类型不一致)的错误提示,并且不保存任何文件内容、不创建附件记录。
4. IF `ATTACHMENT_USAGE` 为 `INLINE_IMAGE` 且按文件内容识别的类型不是图片, THEN THE Attachment_Service SHALL 拒绝上传、返回指明文件不是图片的错误提示,并且不保存任何文件内容、不创建附件记录。
5. WHERE `ATTACHMENT_COMPRESS_FLAG` 开启, WHEN 附件通过校验, THE Attachment_Service SHALL 按 `ATTACHMENT_COMPRESS_PARAM` 压缩上传文件后再存储。
6. WHERE `ATTACHMENT_RENAME_FLAG` 开启, WHEN 附件通过校验, THE Attachment_Service SHALL 按 `ATTACHMENT_RENAME_RULE` 生成存储名,并保留原始文件名用于显示。
7. WHEN 附件上传成功, THE Attachment_Service SHALL 将 `ATTACHMENT_STORAGE_KEY` 存为相对存储根的键(不含存储根路径前缀),并记录上传时生效的 `ATTACHMENT_CONFIG_ID`。
8. WHEN 保存 Markdown 描述, THE Attachment_Service SHALL 解析 `attachment://ATTACHMENT_ID` 引用并将被引用的 `INLINE_IMAGE` 绑定到该对象。
9. IF 保存 Markdown 描述时 `attachment://ATTACHMENT_ID` 引用的附件不存在、不是 `INLINE_IMAGE`,或已绑定到其他对象, THEN THE Attachment_Service SHALL 拒绝保存该描述,返回指明无效引用及其 `ATTACHMENT_ID` 的错误提示,并保持该对象原有描述和绑定关系不变。
10. WHEN 渲染 Markdown 描述, THE Attachment_Service SHALL 将 `attachment://ATTACHMENT_ID` 替换为带鉴权的下载地址。
11. IF 用户没有所属对象的访问权限, THEN THE Attachment_Service SHALL 拒绝读取该附件,返回无权限的错误提示,并且不返回文件内容。
12. WHEN 定时清理任务运行, THE Attachment_Service SHALL 删除满足以下任一条件的 `INLINE_IMAGE`:(a) 已绑定对象的描述中不再引用该附件;(b) 未绑定时间超过 `ATTACHMENT_UNBOUND_TTL_HOUR`(默认 24 小时,取值范围 1 至 720 小时)。
13. IF `INLINE_IMAGE` 被任一 Story_Change_Log 快照引用, THEN THE Attachment_Service SHALL 在清理时保留该附件,即使其满足删除条件。
14. WHEN 管理员修改 Attachment_Config, THE Attachment_Service SHALL 新增一条记录并设为生效、保留旧记录,同一时间仅一条生效,并写入类型为 `CONFIG` 的 Operation_Log。
15. WHEN Attachment_Config 被修改, THE Attachment_Service SHALL 仅对修改生效之后开始上传的文件应用新配置,并保证修改前已有附件仍可按其记录的 `ATTACHMENT_CONFIG_ID` 读取。

### Requirement 18: Markdown 文本字段

**User Story:** As a 项目成员, I want 在描述类字段中使用 Markdown 并粘贴图片, so that 内容表达更清晰。

#### Acceptance Criteria

1. THE Taskwise SHALL 将 `TICKET_DESC`、`REQUIREMENT_DESC`、`STORY_DESC`、`STORY_ACCEPTANCE_CRITERIA`、`TASK_DESC`、`BUG_DESC`、`NOTE_BODY`、`TEST_CASE_PRECONDITION`、`TEST_CASE_STEP_ACTION`、`TEST_CASE_STEP_EXPECTED`、`TEST_CASE_RUN_REMARK`、`TEST_REPORT_DESC`、`TEST_REPORT_CONCLUSION`、`RELEASE_NOTE` 存为 Markdown 原文,保存时不改写文本内容。
2. WHEN 项目成员在上述字段中粘贴图片并通过上传校验, THE Taskwise SHALL 创建一条 `ATTACHMENT_USAGE` 为 `INLINE_IMAGE`、`ATTACHMENT_OBJECT_ID` 为空(未绑定)的 `ATTACHMENT` 记录,并在光标处插入 `![image](attachment://ATTACHMENT_ID)`,其中 `ATTACHMENT_ID` 为该记录的 ID。
3. IF 粘贴的图片不是图片类型(按文件内容识别)或大小超过生效的 `ATTACHMENT_CONFIG.ATTACHMENT_MAX_SIZE_MB`, THEN THE Taskwise SHALL 拒绝上传,不创建 `ATTACHMENT` 记录,不插入图片引用,保留字段中已输入的文本,并向用户显示说明拒绝原因(类型不符或超出大小上限)的错误提示。
4. WHEN 项目成员保存包含 `![image](attachment://ATTACHMENT_ID)` 的上述字段, THE Taskwise SHALL 在同一事务内把被引用且处于未绑定状态的 `INLINE_IMAGE` 绑定到该对象。
5. IF 保存的字段中引用的 `ATTACHMENT_ID` 不存在,或该附件的 `ATTACHMENT_USAGE` 不是 `INLINE_IMAGE`,或该附件已绑定到其他对象或其他项目, THEN THE Taskwise SHALL 拒绝保存,保持对象原有内容不变,并向用户显示指出无效图片引用的错误提示。
6. WHEN 用户查看含 `![image](attachment://ATTACHMENT_ID)` 的字段, THE Taskwise SHALL 把该引用渲染为图片;IF 用户没有所属对象的访问权限, THEN THE Taskwise SHALL 不返回图片内容。

### Requirement 19: 自定义状态

**User Story:** As a 项目配置人员, I want 按项目自定义工单、需求、故事、缺陷的状态, so that 不同项目可以采用各自的流程。

#### Acceptance Criteria

1. WHEN 用户创建或修改状态, THE Taskwise SHALL 保证 `(PROJECT_ID, STATUS_OBJECT_TYPE, STATUS_CODE)` 唯一, 并在违反唯一性时拒绝该操作且保持原有配置不变。
2. THE Taskwise SHALL 要求每个项目的每个对象类型(工单、需求、故事、缺陷)有且只有一个初始状态,且至少有一个 `DONE` 类别的启用状态。
3. IF 状态配置的修改会使项目内某对象类型的初始状态数量不等于 1 或启用的 `DONE` 类别状态数量小于 1, THEN THE Taskwise SHALL 拒绝该修改, 向用户返回指明违反规则及对象类型的错误提示, 并保持原有配置不变。
4. WHEN 用户停用被对象使用的状态, THE Taskwise SHALL 在停用生效前提示受影响对象的数量, 并在用户确认后才执行停用; 若用户取消, THE Taskwise SHALL 保持该状态为启用。
5. IF 用户尝试删除已被至少 1 个对象使用的状态, THEN THE Taskwise SHALL 拒绝删除, 提示仅允许停用, 并保持该状态不变。
6. IF 用户尝试停用初始状态, THEN THE Taskwise SHALL 拒绝停用, 返回指明初始状态不可停用的错误提示, 并保持该状态为启用。
7. IF 用户尝试自定义任务、测试用例、迭代、发布或测试报告的状态, THEN THE Taskwise SHALL 拒绝该操作, 并保持这些对象的状态为固定枚举。
8. IF 用户不具备 `PROJECT_CONFIG` 权限而尝试配置状态、流转或条件, THEN THE Taskwise SHALL 拒绝该操作, 返回权限不足的错误提示, 并保持原有配置不变。
9. THE Taskwise SHALL 将业务逻辑依赖于 Status_Category,而不依赖具体状态码。

### Requirement 20: 状态流转规则

**User Story:** As a 项目配置人员, I want 以白名单方式配置流转并限制角色和条件, so that 状态变化符合项目流程。

#### Acceptance Criteria

1. WHEN 用户请求将对象从状态 A 流转到状态 B, THE Status_Engine SHALL 仅在同一项目、同一 STATUS_OBJECT_TYPE 下存在 FROM_STATUS_ID 为 A 且 TO_STATUS_ID 为 B 的启用 Status_Transition 记录时执行该流转。
2. IF 请求的流转不存在对应的启用 Status_Transition 记录, THEN THE Status_Engine SHALL 拒绝流转并返回指明流转未被允许的错误提示,且对象状态、关闭时间、关闭原因保持不变,不写入 Status_Log。
3. WHEN 保存 Status_Transition 配置, THE Taskwise SHALL 校验 `(PROJECT_ID, STATUS_OBJECT_TYPE, FROM_STATUS_ID, TO_STATUS_ID)` 唯一、FROM_STATUS_ID 不等于 TO_STATUS_ID,且起点和终点状态均属于该记录的 PROJECT_ID 和 STATUS_OBJECT_TYPE。
4. IF Status_Transition 配置违反第 3 条中的任一校验, THEN THE Taskwise SHALL 拒绝保存并返回指明违反规则的错误提示,且已保存的流转配置保持不变。
5. WHEN 保存流转配置, THE Taskwise SHALL 校验同一项目、同一对象类型下每个非初始的启用状态至少有一条以其为 TO_STATUS_ID 的启用 Status_Transition 记录,不满足时拒绝保存并返回错误提示,列出缺少入边的状态名称。
6. WHEN 用户执行流转, THE Status_Engine SHALL 校验用户在该项目拥有 `PROJECT_EDIT` 权限。
7. IF 用户在该项目不具备 `PROJECT_EDIT` 权限, THEN THE Status_Engine SHALL 拒绝流转并返回指明权限不足的错误提示,且对象状态保持不变。
8. WHERE 流转配置了允许的项目角色, THE Status_Engine SHALL 仅允许在该项目担任这些角色中至少一个的用户执行该流转,并对不担任任何所列角色的用户拒绝流转,返回指明角色不符的错误提示。
9. WHEN 用户执行流转, THE Status_Engine SHALL 校验该流转的全部启用条件,仅当全部满足时才允许流转;该流转没有启用条件时视为通过。
10. IF 任一启用的流转条件不满足, THEN THE Status_Engine SHALL 拒绝流转,返回该条件配置的错误提示(未配置时返回默认提示,默认提示需指明未满足的条件名称),且对象状态、关闭时间、关闭原因保持不变,不写入 Status_Log。
11. WHEN 对象从非 `DONE` 类别的状态进入 `DONE` 类别的状态, THE Status_Engine SHALL 将关闭时间写为当前服务器时间并写入关闭原因。
12. WHEN 对象在 `DONE` 类别内部的两个状态之间流转, THE Status_Engine SHALL 保持已有的关闭时间不变。
13. WHEN 对象从 `DONE` 类别的状态流转到非 `DONE` 类别的状态, THE Status_Engine SHALL 将关闭时间和关闭原因清空。
14. WHEN 流转条件为 `REQUIRE_CHILDREN_DONE`, THE Status_Engine SHALL 对需求检查其全部故事均处于 `DONE` 类别,对故事检查其全部任务均处于 `DONE` 类别或 `CANCELLED` 状态,任一子对象不满足即判定条件不满足;没有子对象时判定为满足。
15. WHEN 流转条件为 `REQUIRE_NO_OPEN_BUG`, THE Status_Engine SHALL 检查 `BUG.STORY_ID` 指向该故事的全部缺陷均处于 `DONE` 类别,任一缺陷不处于 `DONE` 类别即判定条件不满足;没有关联缺陷时判定为满足。
16. THE Taskwise SHALL 提供 3.6 节所列的工单、需求、故事、缺陷默认流转与默认条件,作为创建项目时复制到新项目的系统默认值。
17. WHEN 流转被允许并执行, THE Status_Engine SHALL 在同一个事务中完成对象状态变更(含关闭时间和关闭原因的变更)和 Status_Log 写入。
18. IF 状态变更或 Status_Log 写入任一步失败, THEN THE Status_Engine SHALL 回滚该事务,使对象状态、关闭时间、关闭原因与 Status_Log 均保持流转前的状态,并返回指明流转失败的错误提示。

### Requirement 21: 故事版本与变更管理

**User Story:** As a 项目成员, I want 故事内容变更时有版本和快照并让受影响任务确认, so that 变更可追溯且任务不会遗漏变更。

#### Acceptance Criteria

1. WHEN 故事被创建, THE Change_Service SHALL 将 Story_Version 设为 1。
2. WHEN 故事完成变更, THE Change_Service SHALL 将 Story_Version 加 1,且除此之外 THE Change_Service SHALL 不修改 Story_Version。
3. WHILE 故事处于 `BACKLOG`, THE Taskwise SHALL 允许修改 Snapshot_Field,且不修改 Story_Version、不写入 Story_Change_Log 快照。
4. WHEN 故事首次进入 `READY`, THE Change_Service SHALL 写入 Story_Version 为 1 的基线快照,`STORY_CHANGE_REASON` 为空,快照包含全部 Snapshot_Field。
5. WHILE 故事已进入 `READY` 且不处于 `CHANGING`, THE Taskwise SHALL 拒绝对 Snapshot_Field 的修改,返回指明故事需先发起变更的错误提示,并保持 Snapshot_Field 原值不变。
6. WHEN 用户对处于 `READY`、`IN_PROGRESS` 或 `IN_TEST` 的故事发起变更, THE Change_Service SHALL 将故事状态改为 `CHANGING`,并将变更前状态写入 Status_Log。
7. IF 用户对处于 `BACKLOG`、`CHANGING`、`ACCEPTED` 或 `CLOSED` 的故事发起变更, THEN THE Change_Service SHALL 拒绝发起,返回指明当前状态不允许变更的错误提示,并保持故事状态、Story_Version 与任务状态不变。
8. WHEN 故事进入 `CHANGING`, THE Change_Service SHALL 在同一事务内将其下状态为 `TODO`、`IN_PROGRESS`、`BLOCKED` 的任务改为 `PARENT_CHANGING`,并把各任务原状态写入 `TASK_STATUS_BEFORE_CHANGE`;若事务失败,则全部回滚,故事与任务状态均不变。
9. WHEN 故事完成变更, THE Change_Service SHALL 在同一事务内完成以下操作:将 Story_Version 加 1;写入包含 `STORY_CHANGE_REASON` 与全部 Snapshot_Field 快照的 Story_Change_Log;将其下 `PARENT_CHANGING` 的任务改为 `CHANGE_PENDING_CONFIRM`;向这些任务的 `RESPONSIBLE` 各发送一条通知。
10. IF 故事完成变更时 `STORY_CHANGE_REASON` 为空, THEN THE Change_Service SHALL 拒绝完成变更,返回指明变更原因必填的错误提示,并保持 Story_Version、故事状态与任务状态不变。
11. IF 事务失败导致故事完成变更未能提交, THEN THE Change_Service SHALL 回滚该事务内的全部修改,并返回指明变更失败的错误提示。
12. THE Taskwise SHALL 保证 `(STORY_ID, STORY_VERSION)` 在 Story_Change_Log 中唯一;IF 写入会造成重复, THEN THE Taskwise SHALL 拒绝写入并回滚所属事务。
13. WHEN 故事离开 `CHANGING`, THE Taskwise SHALL 仅允许目标状态为 `READY`、`IN_PROGRESS`、`IN_TEST`,并将取自 Status_Log 的变更前状态作为默认选中项。
14. WHEN 故事从 `CHANGING` 转入 `IN_TEST`, THE Status_Engine SHALL 要求其下全部任务处于 `DONE` 或 `CANCELLED`。
15. IF 故事从 `CHANGING` 转入 `IN_TEST` 时其下存在状态不是 `DONE` 或 `CANCELLED` 的任务, THEN THE Status_Engine SHALL 拒绝转换,返回指明存在未完成任务的错误提示,并保持故事状态为 `CHANGING`。
16. WHEN 故事在 `CHANGING` 状态下被关闭, THE Change_Service SHALL 在同一事务内将其下 `PARENT_CHANGING` 的任务改为 `CANCELLED`。
17. WHEN 任务责任人确认处于 `CHANGE_PENDING_CONFIRM` 的任务的变更, THE Change_Service SHALL 将任务状态恢复为 `TASK_STATUS_BEFORE_CHANGE` 的值,将 `TASK_BASE_VERSION` 更新为故事当前 Story_Version,并清空 `TASK_STATUS_BEFORE_CHANGE`。
18. WHEN 任务责任人确认处于 `CHANGE_PENDING_CONFIRM` 的任务的变更且所属故事处于 `READY`, THE Change_Service SHALL 将任务状态恢复为 `TODO`,并更新 `TASK_BASE_VERSION`、清空 `TASK_STATUS_BEFORE_CHANGE`。
19. WHEN 任务责任人确认变更并选择因变更不再需要而取消任务, THE Change_Service SHALL 将任务状态改为 `CANCELLED`,更新 `TASK_BASE_VERSION` 并清空 `TASK_STATUS_BEFORE_CHANGE`。
20. IF 非该任务 `RESPONSIBLE` 的用户尝试确认变更, THEN THE Change_Service SHALL 拒绝确认,返回指明无权限的错误提示,并保持任务状态与 `TASK_BASE_VERSION` 不变。
21. WHILE 任务处于 `TODO`、`IN_PROGRESS` 或 `BLOCKED`, THE Taskwise SHALL 在其 `TASK_BASE_VERSION` 小于 `STORY_VERSION` 时将其标识为尚未确认最新变更。
22. THE Taskwise SHALL 对状态为 `DONE` 和 `CANCELLED` 的任务不进行版本确认判断,且不将其标识为尚未确认最新变更。
23. WHEN 故事进入 `CHANGING`, THE Taskwise SHALL 保持其下全部测试用例的状态不变。

### Requirement 22: 操作日志

**User Story:** As a 合规审计人员, I want 记录用户通过后端接口执行的操作, so that 页面操作可追溯。

#### Acceptance Criteria

1. WHEN 用户通过后端接口执行操作, THE Operation_Logger SHALL 在该请求处理完成后记录一条 Operation_Log,包含页面标识、操作类型、对象、结果(成功或失败)、耗时(毫秒)、来源 IP 和追踪标识。
2. THE Operation_Logger SHALL 将 `OPERATION_TYPE` 的取值限定为 `VIEW`、`QUERY`、`CREATE`、`UPDATE`、`DELETE`、`STATUS_CHANGE`、`ASSIGN`、`EXPORT`、`LOGIN`、`LOGOUT`、`CONFIG`。
3. WHEN Operation_Logger 写入 Operation_Log, THE Operation_Logger SHALL 以异步方式写入,且业务请求的响应时间不因日志写入增加超过 50 毫秒。
4. IF 日志写入失败, THEN THE Operation_Logger SHALL 在 60 秒内发出告警,并保持该业务操作的执行结果和已提交数据不变。
5. WHEN Operation_Logger 写入 `OPERATION_DETAIL`, THE Operation_Logger SHALL 在写入前将密码、令牌(含访问令牌、刷新令牌)、密钥字段的值替换为固定掩码,使原值不出现在已存储的日志中。
6. WHERE 事件发生时用户未登录(如登录失败), THE Operation_Logger SHALL 允许 `ORG_ID`、`PROJECT_ID`、`OPERATION_OBJECT_TYPE`、`OPERATION_OBJECT_ID` 为空,并仍记录其余字段。
7. WHEN 对象内容字段被修改, THE Operation_Logger SHALL 在 `OPERATION_DETAIL` 中记录每个被修改字段的字段名、修改前值和修改后值。
8. WHEN 配置(状态、流转、枚举、通知规则、系统参数、附件配置、归档策略)被修改, THE Operation_Logger SHALL 写入 `OPERATION_TYPE` 为 `CONFIG` 的 Operation_Log。
9. WHEN 用户查看项目操作日志, THE Taskwise SHALL 校验该用户在该项目内拥有 `LOG_VIEW` 权限。
10. IF 用户查看项目操作日志时不具备 `LOG_VIEW` 权限, THEN THE Taskwise SHALL 拒绝该请求,返回权限不足的错误提示,且不返回任何日志内容。

### Requirement 23: 操作日志归档

**User Story:** As an Admin, I want 超期的操作日志自动迁入归档表, so that 热表保持精简且历史永久保留。

#### Acceptance Criteria

1. THE Taskwise SHALL 为每个组织保存一条 Archive_Policy,默认 `ARCHIVE_HOT_DAYS` 为 90,取值范围为 1 至 3650 的整数(单位:天),并仅允许 Admin 修改。
2. IF 非 Admin 用户或 `ARCHIVE_HOT_DAYS` 取值超出 1 至 3650 的整数范围的请求试图修改 Archive_Policy, THEN THE Taskwise SHALL 拒绝该修改、保留原 `ARCHIVE_HOT_DAYS` 值不变,并向调用方返回指明拒绝原因(无权限或取值越界)的错误提示。
3. WHEN 每天 02:00(组织所在时区)到达, THE Archive_Job SHALL 将 `OPERATION_TIME` 早于当前时间减去 `ARCHIVE_HOT_DAYS` 天的日志从 Operation_Log 迁入 Operation_Log_Archive。
4. WHILE Archive_Job 迁移日志, THE Archive_Job SHALL 按每批最多 1000 条迁移,并在同一事务内先写入 Operation_Log_Archive,写入成功后再从 Operation_Log 删除该批日志。
5. IF 某一批迁移失败, THEN THE Archive_Job SHALL 回滚该批事务使该批日志仍保留在 Operation_Log 且未写入 Operation_Log_Archive,将本次 `ARCHIVE_JOB_LOG` 状态置为 `FAIL`,并在下次运行时从剩余未归档日志继续,且同一条日志在 Operation_Log_Archive 中不出现多于一次。
6. IF 同一组织已有状态为 `RUNNING` 的 Archive_Job 时又触发新的 Archive_Job, THEN THE Taskwise SHALL 不启动新的 Archive_Job,并保持已运行的 Archive_Job 不受影响。
7. WHEN Archive_Job 开始运行, THE Archive_Job SHALL 写入一条状态为 `RUNNING` 的 `ARCHIVE_JOB_LOG`,并在运行结束时将其状态更新为 `SUCCESS` 或 `FAIL`,同时记录开始时间、结束时间和已迁移日志条数。
8. THE Taskwise SHALL 永久保留 Operation_Log_Archive 中的日志,不提供自动清理。
9. WHEN 用户查询操作日志且查询时间范围全部早于归档分界时间(当前时间减去 `ARCHIVE_HOT_DAYS` 天), THE Taskwise SHALL 仅查询 Operation_Log_Archive。
10. WHEN 用户查询操作日志且查询时间范围跨越归档分界时间, THE Taskwise SHALL 联合查询 Operation_Log 与 Operation_Log_Archive,并按 `OPERATION_TIME` 倒序返回合并结果且不含重复日志。
11. THE Taskwise SHALL 对 Status_Log 不执行归档。

### Requirement 24: 项目枚举自定义

**User Story:** As a 项目配置人员, I want 按项目自定义类型、优先级、来源、关闭原因, so that 分类符合项目习惯。

#### Acceptance Criteria

1. THE Taskwise SHALL 仅允许对 `ENUM_ITEM_FIELD` 范围内的类型、来源、优先级和关闭原因字段自定义枚举项。
2. WHEN 用户创建枚举项, THE Taskwise SHALL 保证 `(PROJECT_ID, ENUM_ITEM_FIELD, ENUM_ITEM_CODE)` 唯一,且 `ENUM_ITEM_CODE` 创建后不可修改。
3. IF 用户创建的枚举项与已有 `(PROJECT_ID, ENUM_ITEM_FIELD, ENUM_ITEM_CODE)` 重复,或尝试修改已创建枚举项的 `ENUM_ITEM_CODE`, THEN THE Taskwise SHALL 拒绝该操作,返回指明唯一性冲突或编码不可修改的错误提示,并保持原有枚举项数据不变。
4. WHEN 业务字段被写入, THE Taskwise SHALL 校验码值存在于该项目、该字段的启用项中。
5. IF 业务字段写入的码值不存在于该项目、该字段的启用项中, THEN THE Taskwise SHALL 拒绝该写入,返回指明码值无效的错误提示,并保持该业务字段原值不变。
6. WHEN 枚举项被停用, THE Taskwise SHALL 仅影响新的选择,并保持已有数据和历史名称显示不变。
7. IF 用户尝试删除已被任一业务数据引用的枚举项, THEN THE Taskwise SHALL 拒绝删除,返回指明该枚举项已被使用且仅允许停用的错误提示,并保持该枚举项不变。
8. IF 停用会使某项目的某 `ENUM_ITEM_FIELD` 下启用项数量变为 0, THEN THE Taskwise SHALL 拒绝该停用,返回指明至少需保留 1 个启用项的错误提示,并保持该枚举项状态不变。
9. THE Taskwise SHALL 依据 `ENUM_ITEM_SORT_NO` 判断优先级高低,其中 `ENUM_ITEM_SORT_NO` 数值越小优先级越高,且优先级在各字段、各项目内独立排序。
10. THE Taskwise SHALL 保持 `USER_TYPE`、`TEST_CASE_RUN_RESULT`、`RACI_ROLE`、`REQUIREMENT_RELATION_TYPE`、`STATUS_CATEGORY`、`STATUS_TRANSITION_RULE_TYPE` 及各类对象类型字典为固定枚举,且拒绝对其新增、修改、停用或删除枚举项的请求。
11. WHEN 用户配置枚举项, THE Taskwise SHALL 要求用户拥有 `PROJECT_CONFIG` 权限,IF 用户不具备该权限, THEN THE Taskwise SHALL 拒绝该配置操作并返回权限不足的错误提示。

### Requirement 25: 通知规则配置

**User Story:** As a 项目配置人员, I want 配置哪些对象在哪些场景下通过哪些渠道以哪个模板通知哪些责任角色, so that 关键节点的相关人员得到及时通知。

#### Acceptance Criteria

1. IF 保存的 `NOTIFY_RULE_NAME` 或 `NOTIFY_TEMPLATE_NAME` 为空、长度超过 100 个字符,或与同一项目内已有的同类名称重复, THEN THE Taskwise SHALL 拒绝保存,保持原有配置不变,并返回指明具体名称字段及失败原因的错误提示。
2. IF 用户启用的 Notify_Rule 缺少以下任一项: 至少 1 个对象、至少 1 个场景、至少 1 个接收责任角色(或开启 `NOTIFY_RULE_REQUESTER_FLAG`)、至少 1 个渠道, THEN THE Taskwise SHALL 拒绝启用该规则,保持原有配置不变,并返回指明缺少项的错误提示。
3. IF Notify_Rule 的对象不属于 `TICKET`、`REQUIREMENT`、`STORY`、`TASK`、`BUG`, THEN THE Taskwise SHALL 拒绝保存该规则,并返回指明非法对象的错误提示。
4. IF 同一条 Notify_Rule 中同一渠道关联了多于 1 个模板,或所关联模板的渠道与规则中对应的渠道不一致, THEN THE Taskwise SHALL 拒绝保存该规则,保持原有配置不变,并返回指明冲突渠道的错误提示。
5. WHERE 场景为 `STATUS_CHANGE`, THE Taskwise SHALL 允许配置目标状态码 `NOTIFY_EVENT_TO_STATUS`,其中空字符串表示任意状态,非空值必须是该规则对象在当前项目中已定义的状态码,否则拒绝保存并返回指明非法状态码的错误提示。
6. WHERE 渠道为 `WEBHOOK`, THE Taskwise SHALL 要求填写长度不超过 2048 个字符的 `NOTIFY_WEBHOOK_URL`,并加密存储 `NOTIFY_WEBHOOK_SECRET`,且在配置查询结果中不返回 `NOTIFY_WEBHOOK_SECRET` 的明文。
7. IF 通知模板包含不在固定占位符集合内的占位符, THEN THE Taskwise SHALL 拒绝保存该模板,保持原有模板内容不变,并返回列出所有非法占位符的错误提示。
8. IF 通知模板被至少 1 条通知规则引用, THEN THE Taskwise SHALL 拒绝删除该模板,保留该模板,并返回指明引用该模板的规则的错误提示。
9. IF 用户在创建、修改、启用、停用或删除通知规则或模板时不具有 `PROJECT_CONFIG` 权限, THEN THE Taskwise SHALL 拒绝该操作,保持原有配置不变,并返回指明权限不足的错误提示。
10. WHERE Notify_Rule 开启 `NOTIFY_RULE_REQUESTER_FLAG` 且对象为 `TICKET`, WHEN 该规则被触发, THE Notification_Engine SHALL 将 `TICKET_REQUESTER_ID` 对应的用户加入接收人,并在该用户同时属于责任角色接收人时只向其发送 1 次通知。

### Requirement 26: 通知发送

**User Story:** As a 项目成员, I want 在相关事件发生时收到通知, so that 可以及时处理与自己有关的工作。

#### Acceptance Criteria

1. WHEN 对象被创建、状态变更(写入 Status_Log)、新增备注或内容变更, THE Notification_Engine SHALL 在该事件提交后 5 秒内匹配所有适用的启用 Notify_Rule,并忽略已停用的 Notify_Rule。
2. WHEN 业务字段被保存一次, THE Notification_Engine SHALL 仅触发一次 `CHANGE` 事件,且状态、责任分配、备注和附件的变化不触发 `CHANGE`。
3. WHEN 故事完成变更, THE Notification_Engine SHALL 触发一次 `CHANGE` 事件。
4. WHEN 规则命中, THE Notification_Engine SHALL 将接收人确定为对象 RACI 中规则所选责任角色的用户,并对多个角色下的同一用户去重。
5. WHEN 一个事件命中多条规则, THE Notification_Engine SHALL 将同一接收人在同一渠道的重复通知合并为一条。
6. WHEN 通知生成, THE Notification_Engine SHALL 按渠道渲染模板,并在 Notify_Record 中保存主题和正文快照,且模板后续变更不改变已保存的快照。
7. WHEN 通知需要发送, THE Notification_Engine SHALL 异步发送该通知,且发送失败不改变业务操作的执行结果,也不使其回滚。
8. IF 发送失败, THEN THE Notification_Engine SHALL 自动重试,并在重试次数超过 `NOTIFY_MAX_RETRY_COUNT`(默认 3)后将 Notify_Record 置为 `FAILED` 并保留失败原因。
9. WHERE 渠道为 `WEBHOOK`, THE Notification_Engine SHALL 每个事件写入一条 `USER_ID` 为空的 Notify_Record,并在请求体中带去重后的接收人列表。
10. WHEN 接收人对 `IN_APP` 站内信标记已读, THE Taskwise SHALL 将该记录置为 `READ` 并写入读取时间;若该记录已为 `READ`,THE Taskwise SHALL 保持原读取时间不变。
11. IF 接收用户的 `USER_ENABLED_FLAG` 为否, THEN THE Notification_Engine SHALL 不向该用户发送通知,且不为该用户生成 Notify_Record。
12. IF 事件命中规则但去重后接收人列表为空, THEN THE Notification_Engine SHALL 不生成 Notify_Record,且不影响该业务操作。

### Requirement 27: 系统参数

**User Story:** As an Admin, I want 集中管理全局系统参数, so that 全局行为可以统一调整。

#### Acceptance Criteria

1. THE Taskwise SHALL 提供系统参数 `SPRINT_MAX_ACTIVE_COUNT`(正整数,取值范围 1 到 100,默认 1)、`RELEASE_REQUIRE_STORY_DONE_FLAG`(布尔值,默认开启)、`NOTIFY_MAX_RETRY_COUNT`(整数,取值范围 0 到 10,默认 3)、`ATTACHMENT_UNBOUND_TTL_HOUR`(正整数,单位为小时,取值范围 1 到 720,默认 24)。
2. WHEN Admin 提交系统参数修改且新值通过类型与取值范围校验, THE Taskwise SHALL 保存新值,并在 2 秒内写入类型为 `CONFIG` 的 Operation_Log,其中记录操作人、参数名、修改前的值、修改后的值和修改时间。
3. IF 提交修改的用户不是 Admin, THEN THE Taskwise SHALL 拒绝该修改,保持参数原值不变,并向用户返回表明权限不足的错误提示。
4. IF 提交的参数值类型不符或超出该参数的取值范围, THEN THE Taskwise SHALL 拒绝该修改,保持参数原值不变,并向用户返回指明参数名及有效取值范围的错误提示。
5. WHEN 系统参数修改成功, THE Taskwise SHALL 使新值对其后发起的操作生效,已完成的操作结果保持不变。

### Requirement 28: 外键可空性

**User Story:** As a 领域模型维护者, I want 外键的可空性被明确规定, so that 数据完整性规则一致。

#### Acceptance Criteria

1. THE Taskwise SHALL 仅允许下列外键列的值为 NULL:`USER.DEP_ID`、`REQUIREMENT.MODULE_ID`、`STORY.SPRINT_ID`、`STORY.RELEASE_ID`、`TEST_CASE_RUN.SPRINT_ID`、`BUG.TEST_CASE_RUN_ID`、`BUG.STORY_ID`、`BUG.ENV_ID`、`BUG.SPRINT_ID`、`BUG.FOUND_RELEASE_ID`、`BUG.RELEASE_ID`、`ATTACHMENT.ATTACHMENT_OBJECT_ID`、`NOTIFY_RECORD.USER_ID`、`OPERATION_LOG.ORG_ID`、`OPERATION_LOG.PROJECT_ID`。
2. IF 创建或更新请求将上述清单之外的任一外键列设置为 NULL 或省略该列, THEN THE Taskwise SHALL 拒绝该写入,返回指明违规外键列名的错误提示,并保持该记录在请求前的数据不变(创建时不产生新记录)。
3. IF 请求在清单内的可空外键列中提供了非 NULL 值,且该值在被引用表中不存在对应记录, THEN THE Taskwise SHALL 拒绝该写入,返回指明违规外键列名的错误提示,并保持该记录在请求前的数据不变。
4. WHEN 请求将清单内的可空外键列设置为 NULL, THE Taskwise SHALL 接受该写入并将该列存储为 NULL,且不对该列执行被引用记录存在性校验。

### Requirement 29: 基础数据的序列化与解析

**User Story:** As a 开发人员, I want 结构化字段在存储与读取之间保持一致, so that JSON 类字段不会丢失信息。

#### Acceptance Criteria

1. WHEN 系统写入 `STORY_CHANGE_SNAPSHOT`、`OPERATION_DETAIL`、`ATTACHMENT_COMPRESS_PARAM` 或 `STATUS_TRANSITION_RULE_PARAM` 字段, THE Taskwise SHALL 以 UTF-8 编码的 JSON 文本格式序列化存储该字段。
2. WHEN 系统读取已存储的 JSON 字段, THE Taskwise SHALL 通过 JSON 解析器将其解析为内存对象。
3. WHEN 系统需要输出内存对象, THE Taskwise SHALL 通过格式化器将该对象输出为合法 JSON 文本。
4. IF 提交的 JSON 字段内容不是合法 JSON(包括空字符串、仅含空白字符、语法错误或超过 1 MB), THEN THE Taskwise SHALL 拒绝本次写入, 保持该字段原有已存储内容不变, 并返回错误, 错误中指明出错的字段名称及失败原因类别(非法语法、内容为空或超出大小限制)。
5. IF 已存储的 JSON 字段内容无法被解析, THEN THE Taskwise SHALL 返回错误, 错误中指明字段名称与失败原因类别, 且不修改已存储内容。
6. FOR ALL 有效的 JSON 字段对象, 解析后格式化再解析 SHALL 产生与原对象等价的对象(往返属性), 其中等价指对象的所有键、值、数组元素顺序和值类型均相同, 且不考虑对象键的排列顺序及空白字符差异。
7. WHEN 系统解析 Markdown 文本, THE Taskwise SHALL 提取其中所有形如 `attachment://ATTACHMENT_ID` 的内嵌图片引用, 并通过格式化器将引用集合输出为 Markdown 内嵌图片引用文本。
8. FOR ALL 有效的 `attachment://ATTACHMENT_ID` 引用集合, 解析后格式化再解析 SHALL 产生等价的引用集合(往返属性), 其中等价指引用所含的 `ATTACHMENT_ID` 集合相同, 且不考虑引用出现的顺序与重复次数。
