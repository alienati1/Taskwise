package com.taskwise.api;

import com.taskwise.security.OperatorContext;
import com.taskwise.service.archive.ArchivePolicyService;
import com.taskwise.service.archive.ArchivePolicyService.PolicyView;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 归档策略接口(需求 23.1、23.2)。取值越界、无权限的错误由服务层返回具体原因。 */
@RestController
@RequestMapping("/api/orgs/{orgId}/archive-policy")
public class ArchivePolicyController {

    /** archiveEnabledFlag 为 null 表示保持原值;rowVersion 在策略已存在时必填。 */
    public record UpdateRequest(Integer archiveHotDays, Boolean archiveEnabledFlag, Long rowVersion) {
    }

    public record PolicyResponse(Long archivePolicyId, Long orgId, int archiveHotDays,
            boolean archiveEnabledFlag, Long rowVersion) {
        static PolicyResponse of(PolicyView v) {
            return new PolicyResponse(v.id(), v.orgId(), v.hotDays(), v.enabled(), v.rowVersion());
        }
    }

    private final ArchivePolicyService service;

    public ArchivePolicyController(ArchivePolicyService service) {
        this.service = service;
    }

    @GetMapping
    public PolicyResponse get(@PathVariable Long orgId) {
        return PolicyResponse.of(service.get(orgId));
    }

    @PutMapping
    public PolicyResponse update(@PathVariable Long orgId, @RequestBody UpdateRequest request) {
        return PolicyResponse.of(service.update(OperatorContext.current(), orgId, request.archiveHotDays(),
                request.archiveEnabledFlag(), request.rowVersion()));
    }
}
