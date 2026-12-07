package com.taskwise.domain;

/** OPERATION_LOG.OPERATION_TYPE 的固定 11 种取值(需求 22.2)。 */
public enum OperationType {
    VIEW, QUERY, CREATE, UPDATE, DELETE, STATUS_CHANGE, ASSIGN, EXPORT, LOGIN, LOGOUT, CONFIG
}
