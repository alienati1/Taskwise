package com.taskwise.api;

import com.taskwise.domain.NotifyTemplate;
import com.taskwise.security.OperatorContext;
import com.taskwise.service.notify.NotifyConfigService;
import com.taskwise.service.notify.NotifyConfigService.ChannelInput;
import com.taskwise.service.notify.NotifyConfigService.ChannelView;
import com.taskwise.service.notify.NotifyConfigService.EventInput;
import com.taskwise.service.notify.NotifyConfigService.RuleInput;
import com.taskwise.service.notify.NotifyConfigService.RuleView;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** 通知规则与模板配置接口(需求 25)。名称、占位符等业务校验由服务层完成并返回具体原因。 */
@RestController
@RequestMapping("/api/notify")
public class NotifyConfigController {

    public record EventBody(String notifyEventType, String notifyEventToStatus) {
    }

    /** notifyWebhookSecret 仅用于写入;为 null 表示保持原值,空串表示清除。 */
    public record ChannelBody(String notifyChannelType, Long notifyTemplateId, String notifyWebhookUrl,
            String notifyWebhookSecret) {
    }

    public record RuleRequest(@NotNull Long projectId, String notifyRuleName, boolean notifyRuleRequesterFlag,
            boolean notifyRuleEnabledFlag, List<String> objects, List<EventBody> events, List<String> roles,
            List<ChannelBody> channels, Long rowVersion) {
        RuleInput toInput() {
            return new RuleInput(notifyRuleName, notifyRuleRequesterFlag, notifyRuleEnabledFlag, objects,
                    events == null ? null
                            : events.stream().map(e -> new EventInput(e.notifyEventType(),
                                    e.notifyEventToStatus())).toList(),
                    roles,
                    channels == null ? null
                            : channels.stream().map(c -> new ChannelInput(c.notifyChannelType(),
                                    c.notifyTemplateId(), c.notifyWebhookUrl(), c.notifyWebhookSecret())).toList());
        }
    }

    public record EnabledRequest(boolean enabled) {
    }

    public record ChannelResponse(String notifyChannelType, Long notifyTemplateId, String notifyWebhookUrl,
            boolean notifyWebhookSecretConfigured) {
        static ChannelResponse of(ChannelView v) {
            return new ChannelResponse(v.channelType(), v.templateId(), v.webhookUrl(), v.secretConfigured());
        }
    }

    /** 响应不含 NOTIFY_WEBHOOK_SECRET,只给出是否已配置。 */
    public record RuleResponse(Long notifyRuleId, Long projectId, String notifyRuleName,
            boolean notifyRuleRequesterFlag, boolean notifyRuleEnabledFlag, List<String> objects,
            List<EventBody> events, List<String> roles, List<ChannelResponse> channels, Long rowVersion) {
        static RuleResponse of(RuleView v) {
            return new RuleResponse(v.rule().getNotifyRuleId(), v.rule().getProjectId(),
                    v.rule().getNotifyRuleName(), v.rule().isNotifyRuleRequesterFlag(),
                    v.rule().isNotifyRuleEnabledFlag(), v.objects(),
                    v.events().stream().map(e -> new EventBody(e.eventType(), e.toStatus())).toList(), v.roles(),
                    v.channels().stream().map(ChannelResponse::of).toList(), v.rule().getRowVersion());
        }
    }

    public record TemplateRequest(@NotNull Long projectId, String notifyTemplateName, String notifyChannelType,
            String notifyTemplateSubject, String notifyTemplateBody, Long rowVersion) {
    }

    public record TemplateResponse(Long notifyTemplateId, Long projectId, String notifyTemplateName,
            String notifyChannelType, String notifyTemplateSubject, String notifyTemplateBody, Long rowVersion) {
        static TemplateResponse of(NotifyTemplate t) {
            return new TemplateResponse(t.getNotifyTemplateId(), t.getProjectId(), t.getNotifyTemplateName(),
                    t.getNotifyChannelType(), t.getNotifyTemplateSubject(), t.getNotifyTemplateBody(),
                    t.getRowVersion());
        }
    }

    private final NotifyConfigService service;

    public NotifyConfigController(NotifyConfigService service) {
        this.service = service;
    }

    // ---- 规则

    @PostMapping("/rules")
    @ResponseStatus(HttpStatus.CREATED)
    public RuleResponse createRule(@Valid @RequestBody RuleRequest r) {
        return RuleResponse.of(service.createRule(OperatorContext.current(), r.projectId(), r.toInput()));
    }

    @PutMapping("/rules/{ruleId}")
    public RuleResponse updateRule(@PathVariable Long ruleId, @Valid @RequestBody RuleRequest r) {
        return RuleResponse.of(service.updateRule(OperatorContext.current(), ruleId, r.toInput(), r.rowVersion()));
    }

    @PutMapping("/rules/{ruleId}/enabled")
    public RuleResponse setEnabled(@PathVariable Long ruleId, @RequestBody EnabledRequest r) {
        service.setEnabled(OperatorContext.current(), ruleId, r.enabled());
        return RuleResponse.of(service.getRule(OperatorContext.current(), ruleId));
    }

    @DeleteMapping("/rules/{ruleId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteRule(@PathVariable Long ruleId) {
        service.deleteRule(OperatorContext.current(), ruleId);
    }

    @GetMapping("/rules/{ruleId}")
    public RuleResponse getRule(@PathVariable Long ruleId) {
        return RuleResponse.of(service.getRule(OperatorContext.current(), ruleId));
    }

    @GetMapping("/rules")
    public List<RuleResponse> listRules(@RequestParam Long projectId) {
        return service.listRules(OperatorContext.current(), projectId).stream().map(RuleResponse::of).toList();
    }

    // ---- 模板

    @PostMapping("/templates")
    @ResponseStatus(HttpStatus.CREATED)
    public TemplateResponse createTemplate(@Valid @RequestBody TemplateRequest r) {
        return TemplateResponse.of(service.createTemplate(OperatorContext.current(), r.projectId(),
                r.notifyTemplateName(), r.notifyChannelType(), r.notifyTemplateSubject(), r.notifyTemplateBody()));
    }

    @PutMapping("/templates/{templateId}")
    public TemplateResponse updateTemplate(@PathVariable Long templateId, @Valid @RequestBody TemplateRequest r) {
        return TemplateResponse.of(service.updateTemplate(OperatorContext.current(), templateId,
                r.notifyTemplateName(), r.notifyChannelType(), r.notifyTemplateSubject(), r.notifyTemplateBody(),
                r.rowVersion()));
    }

    @DeleteMapping("/templates/{templateId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteTemplate(@PathVariable Long templateId) {
        service.deleteTemplate(OperatorContext.current(), templateId);
    }

    @GetMapping("/templates/{templateId}")
    public TemplateResponse getTemplate(@PathVariable Long templateId) {
        return TemplateResponse.of(service.getTemplate(OperatorContext.current(), templateId));
    }

    @GetMapping("/templates")
    public List<TemplateResponse> listTemplates(@RequestParam Long projectId) {
        return service.listTemplates(OperatorContext.current(), projectId).stream().map(TemplateResponse::of)
                .toList();
    }
}
