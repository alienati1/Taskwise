package com.taskwise.engine.notify;

import com.taskwise.service.notify.NotifyPlaceholders;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure template renderer. Only placeholders in {@link NotifyPlaceholders#ALLOWED} are replaced
 * (a missing value becomes an empty string); anything else, such as JSON braces, stays untouched.
 * For WEBHOOK (JSON) templates the substituted values are JSON-string-escaped so the body stays valid.
 */
public final class NotifyTemplateRenderer {

    private static final Pattern TOKEN = Pattern.compile("\\{([A-Za-z_][A-Za-z0-9_]*)\\}");

    private NotifyTemplateRenderer() {
    }

    public static String render(String template, Map<String, String> values, boolean jsonEscape) {
        if (template == null) {
            return null;
        }
        Matcher m = TOKEN.matcher(template);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            String name = m.group(1);
            String replacement;
            if (NotifyPlaceholders.ALLOWED.contains(name)) {
                String v = values.get(name);
                v = v == null ? "" : v;
                replacement = jsonEscape ? escapeJson(v) : v;
            } else {
                replacement = m.group(0);
            }
            m.appendReplacement(sb, Matcher.quoteReplacement(replacement));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    static String escapeJson(String s) {
        StringBuilder sb = new StringBuilder(s.length() + 8);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        return sb.toString();
    }
}
