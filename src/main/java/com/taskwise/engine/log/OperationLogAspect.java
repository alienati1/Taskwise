package com.taskwise.engine.log;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.taskwise.api.AuthController;
import com.taskwise.domain.OperationResult;
import com.taskwise.domain.OperationType;
import com.taskwise.security.Operator;
import com.taskwise.security.OperatorContext;
import jakarta.servlet.http.HttpServletRequest;
import java.lang.annotation.Annotation;
import java.lang.reflect.Method;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.servlet.HandlerMapping;

/**
 * 拦截 {@code com.taskwise.api} 下所有 REST Controller 调用,在请求处理完成后记录 Operation_Log(需求 22.1)。
 *
 * <p>Controller 返回时,其调用的 Service 事务已提交(open-in-view 已关闭,事务边界在 Service),
 * 因此此处即"事务提交后";写库由 {@link OperationLogRecorder} 提交到专用线程池异步完成,
 * 记录过程中的任何异常都被吞掉并告警,业务结果(返回值或原异常)原样透传。
 */
@Aspect
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class OperationLogAspect {

    private final OperationLogRecorder recorder;
    private final ObjectMapper mapper;
    private final Clock clock;

    public OperationLogAspect(OperationLogRecorder recorder, ObjectMapper mapper, Clock clock) {
        this.recorder = recorder;
        this.mapper = mapper;
        this.clock = clock;
    }

    @Around("within(com.taskwise.api..*) && @within(org.springframework.web.bind.annotation.RestController)")
    public Object around(ProceedingJoinPoint pjp) throws Throwable {
        long start = System.nanoTime();
        OperationChangeCollector.begin();
        Object result = null;
        Throwable failure = null;
        try {
            result = pjp.proceed();
            return result;
        } catch (Throwable t) {
            failure = t;
            throw t;
        } finally {
            long durationMs = (System.nanoTime() - start) / 1_000_000L;
            ArrayNode changes = OperationChangeCollector.drain();
            try {
                recorder.record(buildEntry(pjp, result, failure, durationMs, changes));
            } catch (Throwable ignored) {
                // 构造日志条目失败也不得影响业务;无条目可告警,仅丢弃
            }
        }
    }

    private OperationLogEntry buildEntry(ProceedingJoinPoint pjp, Object result, Throwable failure,
            long durationMs, ArrayNode changes) {
        MethodSignature sig = (MethodSignature) pjp.getSignature();
        Method method = sig.getMethod();
        Class<?> controller = pjp.getTarget() != null ? pjp.getTarget().getClass() : method.getDeclaringClass();
        OperationLogged declared = method.getAnnotation(OperationLogged.class);

        HttpServletRequest request = currentRequest();
        String httpMethod = request != null ? request.getMethod() : null;
        String route = request != null ? attr(request, HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE) : null;
        Map<String, String> pathVars = pathVariables(request);

        String name = OperationLogResolver.controllerName(controller);
        OperationType type = OperationLogResolver.resolveType(
                declared != null ? declared.type() : null, httpMethod, route);
        String page = declared != null && !declared.page().isEmpty() ? declared.page() : name;
        String objectType = declared != null && !declared.objectType().isEmpty() ? declared.objectType() : name;

        Long userId = OperatorContext.currentOptional().map(Operator::userId).orElse(null);
        if (userId == null && result instanceof AuthController.LoginResponse login) {
            userId = login.userId();
        }
        Long objectId = OperationLogResolver.resolveObjectId(pathVars);
        // 未登录事件(登录失败等)没有可靠的组织/项目/对象,允许为空(需求 22.6)
        boolean anonymous = userId == null;

        ObjectNode detail = JsonNodeFactory.instance.objectNode();
        JsonNode body = requestBody(method, pjp.getArgs());
        if (body != null) {
            detail.set("request", OperationDetailSanitizer.sanitize(body));
        }
        JsonNode query = queryParams(request);
        if (query != null) {
            detail.set("query", OperationDetailSanitizer.sanitize(query));
        }
        if (!changes.isEmpty()) {
            detail.set("changes", changes);
        }

        String action = (httpMethod != null ? httpMethod + " " : "") + (route != null ? route : method.getName());
        return new OperationLogEntry(
                anonymous ? null : OperationLogResolver.resolveOrgId(pathVars),
                anonymous ? null : OperationLogResolver.resolveProjectId(pathVars),
                userId, page, action, type,
                anonymous || objectId == null ? null : objectType,
                anonymous ? null : objectId,
                detail.isEmpty() ? null : detail,
                failure == null ? OperationResult.SUCCESS : OperationResult.FAIL,
                failure == null ? null : failure.getClass().getSimpleName() + ": " + failure.getMessage(),
                LocalDateTime.now(clock), durationMs,
                request != null ? request.getRemoteAddr() : null,
                request != null ? request.getHeader("User-Agent") : null,
                traceId(request));
    }

    private JsonNode requestBody(Method method, Object[] args) {
        Annotation[][] annotations = method.getParameterAnnotations();
        for (int i = 0; i < annotations.length && i < args.length; i++) {
            for (Annotation a : annotations[i]) {
                if (a instanceof RequestBody && args[i] != null) {
                    try {
                        return mapper.valueToTree(args[i]);
                    } catch (RuntimeException e) {
                        return null;
                    }
                }
            }
        }
        return null;
    }

    private static JsonNode queryParams(HttpServletRequest request) {
        if (request == null || request.getParameterMap().isEmpty()) {
            return null;
        }
        ObjectNode node = JsonNodeFactory.instance.objectNode();
        for (Map.Entry<String, String[]> e : request.getParameterMap().entrySet()) {
            String[] values = e.getValue();
            if (values.length == 1) {
                node.put(e.getKey(), values[0]);
            } else {
                ArrayNode arr = node.putArray(e.getKey());
                for (String v : values) {
                    arr.add(v);
                }
            }
        }
        return node;
    }

    private static String traceId(HttpServletRequest request) {
        String id = MDC.get("traceId");
        if ((id == null || id.isBlank()) && request != null) {
            id = request.getHeader("X-Trace-Id");
            if (id == null || id.isBlank()) {
                id = request.getHeader("X-Request-Id");
            }
        }
        return id == null || id.isBlank() ? UUID.randomUUID().toString() : id;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, String> pathVariables(HttpServletRequest request) {
        if (request == null) {
            return Map.of();
        }
        Object vars = request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);
        return vars instanceof Map<?, ?> ? (Map<String, String>) vars : Map.of();
    }

    private static String attr(HttpServletRequest request, String name) {
        Object v = request.getAttribute(name);
        return v == null ? null : v.toString();
    }

    private static HttpServletRequest currentRequest() {
        RequestAttributes attrs = RequestContextHolder.getRequestAttributes();
        return attrs instanceof ServletRequestAttributes sra ? sra.getRequest() : null;
    }
}
