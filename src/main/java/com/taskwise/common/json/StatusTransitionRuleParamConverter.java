package com.taskwise.common.json;

import jakarta.persistence.Converter;

@Converter
public class StatusTransitionRuleParamConverter extends AbstractJsonAttributeConverter {
    public StatusTransitionRuleParamConverter() {
        super("STATUS_TRANSITION_RULE_PARAM");
    }
}
