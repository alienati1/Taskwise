package com.taskwise.service.notify;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 通知模板占位符白名单校验(需求 25.7)。纯函数,无外部依赖。
 * 占位符形如 {NAME},NAME 由字母、数字、下划线组成且以字母或下划线开头;
 * WEBHOOK 模板中的 JSON 花括号(后接引号、冒号、空白等)不会被识别为占位符。
 */
public final class NotifyPlaceholders {

    /** 固定占位符集合(不含花括号)。 */
    public static final Set<String> ALLOWED = Set.of("OBJECT_TYPE", "OBJECT_ID", "OBJECT_TITLE", "OBJECT_URL",
            "EVENT_TYPE", "EVENT_TIME", "OPERATOR_NAME", "FROM_STATUS", "TO_STATUS", "NOTE_BODY", "STORY_VERSION");

    private static final Pattern TOKEN = Pattern.compile("\\{([A-Za-z_][A-Za-z0-9_]*)\\}");

    private NotifyPlaceholders() {
    }

    /** 返回所有文本中不在白名单内的占位符(带花括号),按首次出现顺序去重。 */
    public static List<String> illegal(String... texts) {
        Set<String> found = new LinkedHashSet<>();
        if (texts != null) {
            for (String text : texts) {
                if (text == null) {
                    continue;
                }
                Matcher m = TOKEN.matcher(text);
                while (m.find()) {
                    if (!ALLOWED.contains(m.group(1))) {
                        found.add("{" + m.group(1) + "}");
                    }
                }
            }
        }
        return new ArrayList<>(found);
    }
}
