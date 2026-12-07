package com.taskwise.common.exception;

import com.taskwise.common.error.ErrorCode;

public class TransitionRuleViolationException extends DomainException {
    public TransitionRuleViolationException(String message, String ruleName) {
        super(ErrorCode.TRANSITION_RULE_VIOLATION, message);
        with("rule", ruleName);
    }
}
