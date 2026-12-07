package com.taskwise.engine.status;

/**
 * 一次流转的操作人输入。
 *
 * @param closeReason 本次操作指定的关闭原因(进入 DONE 类别时使用)
 * @param remark      写入 Status_Log 的备注,可空
 */
public record TransitionInput(String closeReason, String remark) {

    public static TransitionInput none() {
        return new TransitionInput(null, null);
    }

    public static TransitionInput withCloseReason(String closeReason) {
        return new TransitionInput(closeReason, null);
    }
}
