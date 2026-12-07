package com.taskwise.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.taskwise.domain.StatusTransition;
import com.taskwise.domain.StatusTransitionRole;
import com.taskwise.domain.StatusTransitionRule;
import com.taskwise.security.OperatorContext;
import com.taskwise.service.config.StatusTransitionService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Set;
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

@RestController
@RequestMapping("/api/status-transitions")
public class StatusTransitionController {

    public record CreateTransitionRequest(@NotNull Long projectId, @NotBlank String statusObjectType,
            @NotNull Long fromStatusId, @NotNull Long toStatusId, @Size(max = 100) String statusTransitionName) {
    }

    public record DraftRequest(@NotNull Long fromStatusId, @NotNull Long toStatusId,
            @Size(max = 100) String statusTransitionName) {
    }

    public record SaveConfigurationRequest(@NotNull Long projectId, @NotBlank String statusObjectType,
            @NotNull List<@Valid DraftRequest> transitions) {
    }

    public record RolesRequest(@NotNull Set<Long> roleIds) {
    }

    public record RuleRequest(@NotBlank String ruleType, JsonNode ruleParam, @Size(max = 500) String errorMsg,
            boolean enabled, Long rowVersion) {
    }

    public record TransitionResponse(Long statusTransitionId, Long projectId, String statusObjectType,
            Long fromStatusId, Long toStatusId, String statusTransitionName, Long rowVersion) {
        static TransitionResponse of(StatusTransition t) {
            return new TransitionResponse(t.getStatusTransitionId(), t.getProjectId(), t.getStatusObjectType(),
                    t.getFromStatusId(), t.getToStatusId(), t.getStatusTransitionName(), t.getRowVersion());
        }
    }

    public record RuleResponse(Long statusTransitionRuleId, Long statusTransitionId, String ruleType,
            JsonNode ruleParam, String errorMsg, boolean enabled, Long rowVersion) {
        static RuleResponse of(StatusTransitionRule r) {
            return new RuleResponse(r.getStatusTransitionRuleId(), r.getStatusTransitionId(), r.getRuleType(),
                    r.getRuleParam(), r.getErrorMsg(), r.isEnabledFlag(), r.getRowVersion());
        }
    }

    private final StatusTransitionService service;

    public StatusTransitionController(StatusTransitionService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TransitionResponse create(@Valid @RequestBody CreateTransitionRequest r) {
        return TransitionResponse.of(service.create(OperatorContext.current(), r.projectId(),
                r.statusObjectType(), r.fromStatusId(), r.toStatusId(), r.statusTransitionName()));
    }

    @PutMapping("/configuration")
    public List<TransitionResponse> saveConfiguration(@Valid @RequestBody SaveConfigurationRequest r) {
        List<StatusTransitionService.TransitionDraft> drafts = r.transitions().stream()
                .map(d -> new StatusTransitionService.TransitionDraft(d.fromStatusId(), d.toStatusId(),
                        d.statusTransitionName()))
                .toList();
        return service.saveConfiguration(OperatorContext.current(), r.projectId(), r.statusObjectType(), drafts)
                .stream().map(TransitionResponse::of).toList();
    }

    @DeleteMapping("/{transitionId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long transitionId) {
        service.delete(OperatorContext.current(), transitionId);
    }

    @GetMapping
    public List<TransitionResponse> list(@RequestParam Long projectId, @RequestParam String statusObjectType) {
        return service.list(OperatorContext.current(), projectId, statusObjectType).stream()
                .map(TransitionResponse::of).toList();
    }

    @PutMapping("/{transitionId}/roles")
    public List<Long> setRoles(@PathVariable Long transitionId, @Valid @RequestBody RolesRequest r) {
        return service.setRoles(OperatorContext.current(), transitionId, r.roleIds()).stream()
                .map(StatusTransitionRole::getRoleId).toList();
    }

    @GetMapping("/{transitionId}/roles")
    public List<Long> listRoles(@PathVariable Long transitionId) {
        return service.listRoles(OperatorContext.current(), transitionId).stream()
                .map(StatusTransitionRole::getRoleId).toList();
    }

    @PostMapping("/{transitionId}/rules")
    @ResponseStatus(HttpStatus.CREATED)
    public RuleResponse addRule(@PathVariable Long transitionId, @Valid @RequestBody RuleRequest r) {
        return RuleResponse.of(service.addRule(OperatorContext.current(), transitionId, r.ruleType(),
                r.ruleParam(), r.errorMsg(), r.enabled()));
    }

    @PutMapping("/rules/{ruleId}")
    public RuleResponse updateRule(@PathVariable Long ruleId, @Valid @RequestBody RuleRequest r) {
        return RuleResponse.of(service.updateRule(OperatorContext.current(), ruleId, r.ruleType(),
                r.ruleParam(), r.errorMsg(), r.enabled(), r.rowVersion()));
    }

    @DeleteMapping("/rules/{ruleId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteRule(@PathVariable Long ruleId) {
        service.deleteRule(OperatorContext.current(), ruleId);
    }

    @GetMapping("/{transitionId}/rules")
    public List<RuleResponse> listRules(@PathVariable Long transitionId) {
        return service.listRules(OperatorContext.current(), transitionId).stream().map(RuleResponse::of).toList();
    }
}
