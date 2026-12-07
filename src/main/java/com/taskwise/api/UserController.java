package com.taskwise.api;

import com.taskwise.domain.User;
import com.taskwise.security.OperatorContext;
import com.taskwise.service.admin.UserService;
import com.taskwise.service.admin.UserService.UserCommand;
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

/** 用户接口。请求可含明文密码(仅入站),响应 DTO 不含任何密码字段。 */
@RestController
@RequestMapping("/api/users")
public class UserController {

    public record UserRequest(
            @NotBlank String userType,
            @NotBlank @Size(max = 100) String userAccountName,
            /** 创建时必填;更新时为空表示不修改。 */
            String password,
            @Size(max = 100) String userFirstName,
            @Size(max = 100) String userLastName,
            @Size(max = 100) String userNickname,
            @Size(max = 20) String userGender,
            @Size(max = 255) String userEmail,
            @Size(max = 50) String userPhoneNo,
            boolean userAdminFlag,
            Long depId,
            /** 更新时必填。 */
            Long rowVersion) {
        UserCommand toCommand() {
            return new UserCommand(userType, userAccountName, password, userFirstName, userLastName,
                    userNickname, userGender, userEmail, userPhoneNo, userAdminFlag, depId, rowVersion);
        }
    }

    public record EnableRequest(@NotNull Long rowVersion) {
    }

    public record UserResponse(Long userId, String userType, String userAccountName,
            String userFirstName, String userLastName, String userNickname, String userGender,
            String userEmail, String userPhoneNo, boolean userEnabledFlag, boolean userAdminFlag,
            Long depId, Long rowVersion) {
        static UserResponse of(User u) {
            return new UserResponse(u.getUserId(), u.getUserType(), u.getUserAccountName(),
                    u.getUserFirstName(), u.getUserLastName(), u.getUserNickname(), u.getUserGender(),
                    u.getUserEmail(), u.getUserPhoneNo(), u.isUserEnabledFlag(), u.isUserAdminFlag(),
                    u.getDepId(), u.getRowVersion());
        }
    }

    private final UserService service;

    public UserController(UserService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponse create(@Valid @RequestBody UserRequest request) {
        return UserResponse.of(service.create(OperatorContext.current(), request.toCommand()));
    }

    @PutMapping("/{userId}")
    public UserResponse update(@PathVariable Long userId, @Valid @RequestBody UserRequest request) {
        return UserResponse.of(service.update(OperatorContext.current(), userId, request.toCommand()));
    }

    @PostMapping("/{userId}/disable")
    public UserResponse disable(@PathVariable Long userId, @Valid @RequestBody EnableRequest request) {
        return UserResponse.of(service.setEnabled(OperatorContext.current(), userId, false, request.rowVersion()));
    }

    @PostMapping("/{userId}/enable")
    public UserResponse enable(@PathVariable Long userId, @Valid @RequestBody EnableRequest request) {
        return UserResponse.of(service.setEnabled(OperatorContext.current(), userId, true, request.rowVersion()));
    }

    @DeleteMapping("/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long userId) {
        service.delete(OperatorContext.current(), userId);
    }

    @GetMapping("/{userId}")
    public UserResponse get(@PathVariable Long userId) {
        return UserResponse.of(service.get(userId));
    }

    @GetMapping
    public List<UserResponse> list() {
        return service.list().stream().map(UserResponse::of).toList();
    }
}
