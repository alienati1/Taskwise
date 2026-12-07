package com.taskwise.service.admin;

import com.taskwise.common.exception.DuplicateKeyException;
import com.taskwise.common.exception.OptimisticLockTranslator;
import com.taskwise.common.exception.ReferentialIntegrityException;
import com.taskwise.common.exception.ValidationFailedException;
import com.taskwise.domain.User;
import com.taskwise.repo.DepRepository;
import com.taskwise.repo.UserRepository;
import com.taskwise.security.Operator;
import com.taskwise.security.PermissionChecker;
import java.util.List;
import java.util.Set;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 用户管理(需求 2.1、2.2、2.3、2.6、2.7、2.8、2.9)。
 * 写操作仅 Admin;密码只存哈希;停用只改 USER_ENABLED_FLAG,不触碰历史与 RACI 记录。
 */
@Service
public class UserService {

    static final String EXTERNAL = "EXTERNAL";
    static final Set<String> USER_TYPES = Set.of("INTERNAL", EXTERNAL, "SYSTEM");
    static final int NAME_MAX = 100;
    static final int PASSWORD_MIN = 8;
    /** BCrypt 只处理前 72 字节。 */
    static final int PASSWORD_MAX = 72;

    /** 创建/修改命令。更新时 password 为空表示不修改密码,rowVersion 为必填。 */
    public record UserCommand(String userType, String userAccountName, String password,
            String userFirstName, String userLastName, String userNickname, String userGender,
            String userEmail, String userPhoneNo, boolean userAdminFlag, Long depId, Long rowVersion) {
    }

    private final UserRepository users;
    private final DepRepository deps;
    private final PasswordEncoder encoder;
    private final PermissionChecker permissions;

    public UserService(UserRepository users, DepRepository deps, PasswordEncoder encoder,
            PermissionChecker permissions) {
        this.users = users;
        this.deps = deps;
        this.encoder = encoder;
        this.permissions = permissions;
    }

    @Transactional
    public User create(Operator operator, UserCommand cmd) {
        permissions.requireOrgAdmin(operator);
        validateCommon(cmd);
        validatePassword(cmd.password(), true);
        ensureUnique(cmd.userAccountName(), null);
        User user = new User(cmd.userType(), cmd.userAccountName(), encoder.encode(cmd.password()), cmd.depId());
        apply(user, cmd);
        return save(user);
    }

    @Transactional
    public User update(Operator operator, Long userId, UserCommand cmd) {
        permissions.requireOrgAdmin(operator);
        User user = get(userId);
        VersionCheck.require(user, cmd.rowVersion());
        validateCommon(cmd);
        validatePassword(cmd.password(), false);
        ensureUnique(cmd.userAccountName(), userId);
        user.setUserType(cmd.userType());
        user.setUserAccountName(cmd.userAccountName());
        user.setDepId(cmd.depId());
        if (cmd.password() != null && !cmd.password().isEmpty()) {
            user.setUserPassword(encoder.encode(cmd.password()));
        }
        apply(user, cmd);
        return save(user);
    }

    /** 停用/启用用户:仅改 USER_ENABLED_FLAG,保留全部历史与 RACI 记录(需求 2.6)。 */
    @Transactional
    public User setEnabled(Operator operator, Long userId, boolean enabled, Long rowVersion) {
        permissions.requireOrgAdmin(operator);
        User user = get(userId);
        VersionCheck.require(user, rowVersion);
        user.setUserEnabledFlag(enabled);
        return save(user);
    }

    @Transactional
    public void delete(Operator operator, Long userId) {
        permissions.requireOrgAdmin(operator);
        User user = get(userId);
        user.markDeleted();
        save(user);
    }

    @Transactional(readOnly = true)
    public User get(Long userId) {
        return users.findById(userId)
                .orElseThrow(() -> new ReferentialIntegrityException("用户不存在", "userId"));
    }

    @Transactional(readOnly = true)
    public List<User> list() {
        return users.findAll();
    }

    private void apply(User user, UserCommand cmd) {
        user.setUserFirstName(cmd.userFirstName());
        user.setUserLastName(cmd.userLastName());
        user.setUserNickname(cmd.userNickname());
        user.setUserGender(cmd.userGender());
        user.setUserEmail(cmd.userEmail());
        user.setUserPhoneNo(cmd.userPhoneNo());
        user.setUserAdminFlag(cmd.userAdminFlag());
    }

    private void validateCommon(UserCommand cmd) {
        if (cmd.userType() == null || !USER_TYPES.contains(cmd.userType())) {
            throw new ValidationFailedException("USER_TYPE 取值无效", "userType");
        }
        String name = cmd.userAccountName();
        if (name == null || name.isBlank()) {
            throw new ValidationFailedException("USER_ACCOUNT_NAME 不能为空", "userAccountName");
        }
        if (name.length() > NAME_MAX) {
            throw new ValidationFailedException("USER_ACCOUNT_NAME 超过 " + NAME_MAX + " 个字符", "userAccountName");
        }
        if (!EXTERNAL.equals(cmd.userType()) && cmd.depId() == null) {
            throw new ValidationFailedException("非 EXTERNAL 用户必须指定部门(DEP_ID)", "depId");
        }
        if (cmd.depId() != null && !deps.existsById(cmd.depId())) {
            throw new ReferentialIntegrityException("部门不存在", "depId");
        }
    }

    private void validatePassword(String password, boolean required) {
        boolean absent = password == null || password.isEmpty();
        if (absent) {
            if (required) {
                throw new ValidationFailedException("密码不能为空", "password");
            }
            return;
        }
        if (password.length() < PASSWORD_MIN || password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > PASSWORD_MAX) {
            throw new ValidationFailedException(
                    "密码长度需在 " + PASSWORD_MIN + " 到 " + PASSWORD_MAX + " 之间", "password");
        }
    }

    private void ensureUnique(String accountName, Long selfId) {
        users.findByUserAccountName(accountName)
                .filter(u -> !u.getUserId().equals(selfId))
                .ifPresent(u -> {
                    throw new DuplicateKeyException("USER_ACCOUNT_NAME 重复: " + accountName,
                            "userAccountName", accountName);
                });
    }

    private User save(User user) {
        try {
            return users.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            throw new DuplicateKeyException("USER_ACCOUNT_NAME 重复: " + user.getUserAccountName(),
                    "userAccountName", user.getUserAccountName());
        } catch (RuntimeException e) {
            throw OptimisticLockTranslator.translate(e);
        }
    }
}
