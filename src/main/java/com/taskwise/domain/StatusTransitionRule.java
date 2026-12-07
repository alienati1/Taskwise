package com.taskwise.domain;

import com.fasterxml.jackson.databind.JsonNode;
import com.taskwise.common.json.StatusTransitionRuleParamConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.ColumnTransformer;
import org.hibernate.annotations.SQLRestriction;

/** 流转条件(STATUS_TRANSITION_RULE 表)。条件类型为系统预置枚举,参数为 JSON。 */
@Entity
@Table(name = "STATUS_TRANSITION_RULE")
@SQLRestriction("DELETED_FLAG = false")
public class StatusTransitionRule extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "STATUS_TRANSITION_RULE_ID")
    private Long statusTransitionRuleId;

    @Column(name = "STATUS_TRANSITION_ID", nullable = false, updatable = false)
    private Long statusTransitionId;

    @Column(name = "STATUS_TRANSITION_RULE_TYPE", nullable = false, length = 30)
    private String ruleType;

    @Convert(converter = StatusTransitionRuleParamConverter.class)
    @ColumnTransformer(write = "?::jsonb")
    @Column(name = "STATUS_TRANSITION_RULE_PARAM", columnDefinition = "jsonb")
    private JsonNode ruleParam;

    @Column(name = "STATUS_TRANSITION_RULE_ERROR_MSG", length = 500)
    private String errorMsg;

    @Column(name = "STATUS_TRANSITION_RULE_ENABLED_FLAG", nullable = false)
    private boolean enabledFlag = true;

    protected StatusTransitionRule() {
    }

    public StatusTransitionRule(Long statusTransitionId, String ruleType, JsonNode ruleParam, String errorMsg,
            boolean enabledFlag) {
        this.statusTransitionId = statusTransitionId;
        this.ruleType = ruleType;
        this.ruleParam = ruleParam;
        this.errorMsg = errorMsg;
        this.enabledFlag = enabledFlag;
    }

    public Long getStatusTransitionRuleId() {
        return statusTransitionRuleId;
    }

    public Long getStatusTransitionId() {
        return statusTransitionId;
    }

    public String getRuleType() {
        return ruleType;
    }

    public void setRuleType(String ruleType) {
        this.ruleType = ruleType;
    }

    public JsonNode getRuleParam() {
        return ruleParam;
    }

    public void setRuleParam(JsonNode ruleParam) {
        this.ruleParam = ruleParam;
    }

    public String getErrorMsg() {
        return errorMsg;
    }

    public void setErrorMsg(String errorMsg) {
        this.errorMsg = errorMsg;
    }

    public boolean isEnabledFlag() {
        return enabledFlag;
    }

    public void setEnabledFlag(boolean enabledFlag) {
        this.enabledFlag = enabledFlag;
    }
}
