package com.taskwise.engine.status;

import com.taskwise.domain.DomainObjectType;
import com.taskwise.security.Operator;

/** 工单、需求、故事、缺陷共用的状态流转引擎(需求 6/7/8/12/16/20)。 */
public interface StatusEngine {

    TransitionResult execute(DomainObjectType type, long objectId, long projectId,
            String toStatusCode, Operator operator, TransitionInput input);

    /** 仅判断白名单流转存在、PROJECT_EDIT 权限与角色限制;不评估流转条件。 */
    boolean canTransition(DomainObjectType type, long fromStatusId, long toStatusId, Operator operator);
}
