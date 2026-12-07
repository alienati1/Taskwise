package com.taskwise.api;

import com.taskwise.domain.Raci;
import com.taskwise.security.OperatorContext;
import com.taskwise.service.raci.RaciObjectLookup.UnfinishedAssignment;
import com.taskwise.service.raci.RaciService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/projects/{projectId}/raci")
public class RaciController {

    public record AssignRequest(@NotBlank String objectType, @NotNull Long objectId, @NotNull Long userId,
            @NotBlank String role) {
    }

    public record TransferRequest(@NotBlank String objectType, @NotNull Long objectId, @NotBlank String role,
            @NotNull Long fromUserId, @NotNull Long toUserId) {
    }

    public record RaciResponse(Long raciId, String objectType, Long objectId, Long userId, String role,
            Long projectId) {
        static RaciResponse of(Raci r) {
            return new RaciResponse(r.getId(), r.getObjectType(), r.getObjectId(), r.getUserId(), r.getRole(),
                    r.getProjectId());
        }
    }

    private final RaciService service;

    public RaciController(RaciService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RaciResponse assign(@PathVariable Long projectId, @Valid @RequestBody AssignRequest request) {
        return RaciResponse.of(service.assign(OperatorContext.current(), projectId, request.objectType(),
                request.objectId(), request.userId(), request.role()));
    }

    @PostMapping("/transfer")
    public RaciResponse transfer(@PathVariable Long projectId, @Valid @RequestBody TransferRequest request) {
        return RaciResponse.of(service.transfer(OperatorContext.current(), projectId, request.objectType(),
                request.objectId(), request.role(), request.fromUserId(), request.toUserId()));
    }

    @DeleteMapping("/{raciId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@PathVariable Long projectId, @PathVariable Long raciId) {
        service.remove(OperatorContext.current(), projectId, raciId);
    }

    @GetMapping
    public List<RaciResponse> list(@PathVariable Long projectId, @RequestParam String objectType,
            @RequestParam Long objectId) {
        return service.list(OperatorContext.current(), projectId, objectType, objectId).stream()
                .map(RaciResponse::of).toList();
    }

    @GetMapping("/unfinished")
    public List<UnfinishedAssignment> unfinished(@PathVariable Long projectId, @RequestParam Long userId) {
        return service.listUnfinished(OperatorContext.current(), projectId, userId);
    }
}
