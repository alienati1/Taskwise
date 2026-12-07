package com.taskwise.domain;

import java.util.EnumSet;
import java.util.Set;

/**
 * 多态关联可指向的对象类型(码值与表中 *_OBJECT_TYPE 列一致)。
 * 每个类型声明自己支持哪些多态关联,{@code SoftDeleteService} 据此路由。
 */
public enum DomainObjectType {
    TICKET(true, true, true),
    REQUIREMENT(true, true, true),
    STORY(true, true, true),
    TASK(true, true, true),
    BUG(true, true, true),
    TEST_CASE(false, true, true),
    TEST_CASE_RUN(false, false, true),
    TEST_REPORT(false, false, true),
    NOTE(false, false, true);

    private final boolean raci;
    private final boolean noteAndTag;
    private final boolean attachment;

    DomainObjectType(boolean raci, boolean noteAndTag, boolean attachment) {
        this.raci = raci;
        this.noteAndTag = noteAndTag;
        this.attachment = attachment;
    }

    public boolean supportsRaci() {
        return raci;
    }

    public boolean supportsNote() {
        return noteAndTag;
    }

    public boolean supportsObjectTag() {
        return noteAndTag;
    }

    public boolean supportsAttachment() {
        return attachment;
    }

    public static Set<DomainObjectType> all() {
        return EnumSet.allOf(DomainObjectType.class);
    }
}
