package com.taskwise.api;

import com.taskwise.domain.Org;
import com.taskwise.security.OperatorContext;
import com.taskwise.service.admin.OrgService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/orgs")
public class OrgController {

    public record CreateOrgRequest(@NotBlank @Size(max = 100) String orgName) {
    }

    public record UpdateOrgRequest(@NotBlank @Size(max = 100) String orgName, @NotNull Long rowVersion) {
    }

    public record OrgResponse(Long orgId, String orgName, Long rowVersion) {
        static OrgResponse of(Org o) {
            return new OrgResponse(o.getOrgId(), o.getOrgName(), o.getRowVersion());
        }
    }

    private final OrgService service;

    public OrgController(OrgService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public OrgResponse create(@Valid @RequestBody CreateOrgRequest request) {
        return OrgResponse.of(service.create(OperatorContext.current(), request.orgName()));
    }

    @PutMapping("/{orgId}")
    public OrgResponse update(@PathVariable Long orgId, @Valid @RequestBody UpdateOrgRequest request) {
        return OrgResponse.of(service.update(OperatorContext.current(), orgId,
                request.orgName(), request.rowVersion()));
    }

    @DeleteMapping("/{orgId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long orgId) {
        service.delete(OperatorContext.current(), orgId);
    }

    @GetMapping("/{orgId}")
    public OrgResponse get(@PathVariable Long orgId) {
        return OrgResponse.of(service.get(orgId));
    }

    @GetMapping
    public List<OrgResponse> list() {
        return service.list().stream().map(OrgResponse::of).toList();
    }
}
