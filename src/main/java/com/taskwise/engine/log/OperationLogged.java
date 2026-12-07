package com.taskwise.engine.log;

import com.taskwise.domain.OperationType;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 在 Controller 方法上显式声明操作类型(STATUS_CHANGE、ASSIGN、EXPORT、CONFIG 等无法从 HTTP 方法推断的类型),
 * 以及可选的页面标识、对象类型。未标注的方法由 {@link OperationLogResolver} 按 HTTP 方法与路径推断。
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface OperationLogged {

    OperationType type();

    /** 页面标识;为空时取 Controller 名。 */
    String page() default "";

    /** 对象类型;为空时取 Controller 名。 */
    String objectType() default "";
}
