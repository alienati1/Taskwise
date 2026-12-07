package com.taskwise.api;

import com.taskwise.domain.Status;
import com.taskwise.security.OperatorContext;
import com.taskwise.service.config.StatusService;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/statuses")
public class StatusController {

    public record CreateStatusRequest(@NotNull Long projectId, @NotBlank String statusObjectType,
            @NotBlank @Size(max = 50) String statusCode, @NotBlank @Size(max = 100) String statusName,
            @NotBlank String statusCategory, boolean statusInitialFlag, int statusSortNo) {
    }

    public record UpdateStatusRequest(@NotBlank @Size(max = 100) String statusName,
            @NotBlank String statusCategory, int statusSortNo, @NotNull Long rowVersion) {
    }

    public record VersionRequest(@NotNull Long rowVersion) {
    }

    public record DisableRequest(@NotNull Long rowVersion, boolean confirmed) {
    }

    public record StatusResponse(Long statusId, Long projectId, String statusObjectType, String statusCode,
            String statusName, String statusCategory, boolean statusInitialFlag, int statusSortNo,
            boolean statusEnabledFlag, Long rowVersion) {
        static StatusResponse of(Status s) {
            return new StatusResponse(s.getStatusId(), s.getProjectId(), s.getStatusObjectType(),
                    s.getStatusCode(), s.getStatusName(), s.getStatusCategory(), s.isStatusInitialFlag(),
                    s.getStatusSortNo(), s.isStatusEnabledFlag(), s.getRowVersion());
        }
    }

    /** applied=false 表示存在使用对象且尚未确认,客户端需带 confirmed=true 重新提交。 */
    public record DisableResponse(boolean applied, long affectedCount, StatusResponse status) {
    }

    private final StatusService service;

    public StatusController(StatusService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public StatusResponse create(@Valid @RequestBody CreateStatusRequest r) {
        return StatusResponse.of(service.create(OperatorContext.current(), r.projectId(), r.statusObjectType(),
                r.statusCode(), r.statusName(), r.statusCategory(), r.statusInitialFlag(), r.statusSortNo()));
    }

    @PutMapping("/{statusId}")
    public StatusResponse update(@PathVariable Long statusId, @Valid @RequestBody UpdateStatusRequest r) {
        return StatusResponse.of(service.update(OperatorContext.current(), statusId, r.statusName(),
                r.statusCategory(), r.statusSortNo(), r.rowVersion()));
    }

    @PostMapping("/{statusId}/initial")
    public StatusResponse setInitial(@PathVariable Long statusId, @Valid @RequestBody VersionRequest r) {
        return StatusResponse.of(service.setInitial(OperatorContext.current(), statusId, r.rowVersion()));
    }

    @GetMapping("/{statusId}/disable-impact")
    public long disableImpact(@PathVariable Long statusId) {
        return service.previewDisable(OperatorContext.current(), statusId);
    }

    @PostMapping("/{statusId}/disable")
    public DisableResponse disable(@PathVariable Long statusId, @Valid @RequestBody DisableRequest r) {
        StatusService.DisableOutcome o =
                service.disable(OperatorContext.current(), statusId, r.rowVersion(), r.confirmed());
        return new DisableResponse(o.applied(), o.affectedCount(), StatusResponse.of(o.status()));
    }

    @PostMapping("/{statusId}/enable")
    public StatusResponse enable(@PathVariable Long statusId, @Valid @RequestBody VersionRequest r) {
        return StatusResponse.of(service.enable(OperatorContext.current(), statusId, r.rowVersion()));
    }

    @DeleteMapping("/{statusId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long statusId) {
        service.delete(OperatorContext.current(), statusId);
    }

    @GetMapping
    public List<StatusResponse> list(@RequestParam Long projectId, @RequestParam String statusObjectType) {
        return service.list(OperatorContext.current(), projectId, statusObjectType).stream()
                .map(StatusResponse::of).toList();
    }
}
