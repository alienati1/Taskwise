package com.taskwise.api;

import com.taskwise.domain.Dep;
import com.taskwise.security.OperatorContext;
import com.taskwise.service.admin.DepService;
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
@RequestMapping("/api/deps")
public class DepController {

    public record CreateDepRequest(@NotNull Long orgId, @NotBlank @Size(max = 100) String depName) {
    }

    public record UpdateDepRequest(@NotBlank @Size(max = 100) String depName, @NotNull Long rowVersion) {
    }

    public record DepResponse(Long depId, String depName, Long orgId, Long rowVersion) {
        static DepResponse of(Dep d) {
            return new DepResponse(d.getDepId(), d.getDepName(), d.getOrgId(), d.getRowVersion());
        }
    }

    private final DepService service;

    public DepController(DepService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public DepResponse create(@Valid @RequestBody CreateDepRequest request) {
        return DepResponse.of(service.create(OperatorContext.current(), request.orgId(), request.depName()));
    }

    @PutMapping("/{depId}")
    public DepResponse update(@PathVariable Long depId, @Valid @RequestBody UpdateDepRequest request) {
        return DepResponse.of(service.update(OperatorContext.current(), depId,
                request.depName(), request.rowVersion()));
    }

    @DeleteMapping("/{depId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long depId) {
        service.delete(OperatorContext.current(), depId);
    }

    @GetMapping("/{depId}")
    public DepResponse get(@PathVariable Long depId) {
        return DepResponse.of(service.get(depId));
    }

    @GetMapping
    public List<DepResponse> list(@RequestParam(required = false) Long orgId) {
        return service.list(orgId).stream().map(DepResponse::of).toList();
    }
}
