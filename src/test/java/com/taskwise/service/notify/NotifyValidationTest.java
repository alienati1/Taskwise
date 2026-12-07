package com.taskwise.service.notify;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

/** 占位符白名单、规则启用校验与 Secret 加解密的纯逻辑测试(需求 25.1、25.2、25.6、25.7)。 */
class NotifyValidationTest {

    @Test
    void placeholdersAllowedSetPasses() {
        String body = "{OBJECT_TYPE} {OBJECT_ID} {OBJECT_TITLE} {OBJECT_URL} {EVENT_TYPE} {EVENT_TIME} "
                + "{OPERATOR_NAME} {FROM_STATUS} {TO_STATUS} {NOTE_BODY} {STORY_VERSION}";
        assertThat(NotifyPlaceholders.illegal("{OBJECT_TITLE}", body)).isEmpty();
    }

    @Test
    void placeholdersReportsAllIllegalDistinctInOrder() {
        List<String> bad = NotifyPlaceholders.illegal("主题 {FOO}", "{OBJECT_ID} {bar} {FOO} {OBJECT_id}");
        assertThat(bad).containsExactly("{FOO}", "{bar}", "{OBJECT_id}");
    }

    @Test
    void jsonBracesAreNotPlaceholders() {
        assertThat(NotifyPlaceholders.illegal("{\"id\": \"{OBJECT_ID}\", \"x\": {}, \"y\": { \"a\": 1 }}"))
                .isEmpty();
    }

    @Test
    void enableRequiresObjectEventRoleOrRequesterAndChannel() {
        assertThat(NotifyRuleValidator.missingForEnable(0, 0, 0, false, 0))
                .containsExactly("对象", "场景", "接收责任角色(或通知发起人)", "渠道");
        assertThat(NotifyRuleValidator.missingForEnable(1, 1, 0, true, 1)).isEmpty();
        assertThat(NotifyRuleValidator.missingForEnable(1, 1, 1, false, 0)).containsExactly("渠道");
    }

    @Test
    void nameProblems() {
        assertThat(NotifyRuleValidator.nameProblem(null)).isNotNull();
        assertThat(NotifyRuleValidator.nameProblem("  ")).isNotNull();
        assertThat(NotifyRuleValidator.nameProblem("a".repeat(101))).isNotNull();
        assertThat(NotifyRuleValidator.nameProblem("a".repeat(100))).isNull();
    }

    @Test
    void illegalObjectsListed() {
        assertThat(NotifyRuleValidator.illegalObjects(Arrays.asList("TICKET", "SPRINT", "TEST_CASE", "SPRINT")))
                .containsExactly("SPRINT", "TEST_CASE");
    }

    @Test
    void webhookUrlRules() {
        assertThat(NotifyRuleValidator.webhookUrlProblem(null)).isNotNull();
        assertThat(NotifyRuleValidator.webhookUrlProblem("ftp://x")).isNotNull();
        assertThat(NotifyRuleValidator.webhookUrlProblem("https://" + "a".repeat(2041))).isNotNull(); // 2049
        assertThat(NotifyRuleValidator.webhookUrlProblem("https://" + "a".repeat(2040))).isNull(); // 2048
    }

    @Test
    void cipherRoundTripAndRandomIv() {
        NotifySecretCipher cipher = new NotifySecretCipher(new byte[32]);
        String a = cipher.encrypt("s3cret");
        String b = cipher.encrypt("s3cret");
        assertThat(a).isNotEqualTo(b).doesNotContain("s3cret");
        assertThat(cipher.decrypt(a)).isEqualTo("s3cret");
    }

    @Test
    void cipherWithoutKeyFailsOnUse() {
        NotifySecretCipher cipher = new NotifySecretCipher("");
        assertThatThrownBy(() -> cipher.encrypt("x")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void cipherRejectsBadKeyLength() {
        assertThatThrownBy(() -> new NotifySecretCipher(new byte[10])).isInstanceOf(IllegalArgumentException.class);
    }
}
