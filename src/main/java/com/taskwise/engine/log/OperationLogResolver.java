package com.taskwise.engine.log;

import com.taskwise.domain.OperationType;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** 从 HTTP 方法、路由模板、路径变量推断日志字段的纯函数集合(需求 22.1、22.2、22.6)。 */
public final class OperationLogResolver {

    private static final Set<String> NON_OBJECT_VARS = Set.of("orgId", "projectId");

    private OperationLogResolver() {
    }

    /**
     * 推断操作类型。显式声明优先;其次路由末段 login/logout;其余按 HTTP 方法:
     * GET 且路由以路径变量结尾为 VIEW,否则 QUERY;POST=CREATE,PUT/PATCH=UPDATE,DELETE=DELETE。
     * 结果恒为固定 11 种之一。
     */
    public static OperationType resolveType(OperationType declared, String httpMethod, String routePattern) {
        if (declared != null) {
            return declared;
        }
        String lastSegment = lastSegment(routePattern);
        if ("login".equalsIgnoreCase(lastSegment)) {
            return OperationType.LOGIN;
        }
        if ("logout".equalsIgnoreCase(lastSegment)) {
            return OperationType.LOGOUT;
        }
        String method = httpMethod == null ? "" : httpMethod.toUpperCase(Locale.ROOT);
        switch (method) {
            case "POST":
                return OperationType.CREATE;
            case "PUT":
            case "PATCH":
                return OperationType.UPDATE;
            case "DELETE":
                return OperationType.DELETE;
            case "GET":
                return lastSegment != null && lastSegment.startsWith("{") ? OperationType.VIEW
                        : OperationType.QUERY;
            default:
                return OperationType.QUERY;
        }
    }

    /** 对象 ID:优先路径变量 id,否则取除 orgId/projectId 外第一个可解析为 long 的路径变量。 */
    public static Long resolveObjectId(Map<String, String> pathVars) {
        if (pathVars == null) {
            return null;
        }
        Long byId = parseLong(pathVars.get("id"));
        if (byId != null) {
            return byId;
        }
        for (Map.Entry<String, String> e : pathVars.entrySet()) {
            if (!NON_OBJECT_VARS.contains(e.getKey())) {
                Long v = parseLong(e.getValue());
                if (v != null) {
                    return v;
                }
            }
        }
        return null;
    }

    public static Long resolveProjectId(Map<String, String> pathVars) {
        return pathVars == null ? null : parseLong(pathVars.get("projectId"));
    }

    public static Long resolveOrgId(Map<String, String> pathVars) {
        return pathVars == null ? null : parseLong(pathVars.get("orgId"));
    }

    /** "ProjectMemberController" -> "ProjectMember";用作页面标识与对象类型的默认值。 */
    public static String controllerName(Class<?> controllerClass) {
        String name = controllerClass.getSimpleName();
        // 去除 CGLIB 代理后缀
        int proxy = name.indexOf("$$");
        if (proxy > 0) {
            name = name.substring(0, proxy);
        }
        return name.endsWith("Controller") && name.length() > "Controller".length()
                ? name.substring(0, name.length() - "Controller".length()) : name;
    }

    private static String lastSegment(String route) {
        if (route == null || route.isEmpty()) {
            return null;
        }
        String r = route.endsWith("/") ? route.substring(0, route.length() - 1) : route;
        int i = r.lastIndexOf('/');
        return i < 0 ? r : r.substring(i + 1);
    }

    private static Long parseLong(String s) {
        if (s == null) {
            return null;
        }
        try {
            return Long.valueOf(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
