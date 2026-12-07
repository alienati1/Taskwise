package com.taskwise.repo;

import com.taskwise.domain.User;
import java.util.Optional;

public interface UserRepository extends BaseRepository<User, Long> {
    Optional<User> findByUserAccountName(String userAccountName);

    boolean existsByDepId(Long depId);
}
