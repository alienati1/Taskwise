package com.taskwise.api;

import com.taskwise.domain.EnumItem;
import com.taskwise.security.OperatorContext;
import com.taskwise.service.admin.EnumItemService;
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
@RequestMapping("/api")
public class EnumItemController {

    public record CreateEnumItemRequest(@NotBlank @Size(max = 50) String enumItemField,
            @NotBlank @Size(max = 50) String enumItemCode, @NotBlank @Size(max = 100) String enumItemName,
            @NotNull Integer enumItemSortNo) {
    }

    /** enumItemCode 可选,仅用于识别"试图修改编码"的请求。 */
    public record UpdateEnumItemRequest(String enumItemCode, @NotBlank @Size(max = 100) String enumItemName,
            @NotNull Integer enumItemSortNo, @NotNull Boolean enumItemEnabledFlag, @NotNull Long rowVersion) {
    }

    public record EnumItemResponse(Long enumItemId, Long projectId, String enumItemField, String enumItemCode,
            String enumItemName, Integer enumItemSortNo, boolean enumItemEnabledFlag, Long rowVersion) {
        static EnumItemResponse of(EnumItem i) {
            return new EnumItemResponse(i.getEnumItemId(), i.getProjectId(), i.getEnumItemField(),
                    i.getEnumItemCode(), i.getEnumItemName(), i.getEnumItemSortNo(), i.isEnumItemEnabledFlag(),
                    i.getRowVersion());
        }
    }

    private final EnumItemService service;

    public EnumItemController(EnumItemService service) {
        this.service = service;
    }

    @PostMapping("/projects/{projectId}/enum-items")
    @ResponseStatus(HttpStatus.CREATED)
    public EnumItemResponse create(@PathVariable Long projectId, @Valid @RequestBody CreateEnumItemRequest r) {
        return EnumItemResponse.of(service.create(OperatorContext.current(), projectId, r.enumItemField(),
                r.enumItemCode(), r.enumItemName(), r.enumItemSortNo()));
    }

    @GetMapping("/projects/{projectId}/enum-items")
    public List<EnumItemResponse> list(@PathVariable Long projectId, @RequestParam String field) {
        return service.list(projectId, field).stream().map(EnumItemResponse::of).toList();
    }

    @PutMapping("/enum-items/{enumItemId}")
    public EnumItemResponse update(@PathVariable Long enumItemId, @Valid @RequestBody UpdateEnumItemRequest r) {
        return EnumItemResponse.of(service.update(OperatorContext.current(), enumItemId, r.enumItemCode(),
                r.enumItemName(), r.enumItemSortNo(), r.enumItemEnabledFlag(), r.rowVersion()));
    }

    @DeleteMapping("/enum-items/{enumItemId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long enumItemId) {
        service.delete(OperatorContext.current(), enumItemId);
    }
}
