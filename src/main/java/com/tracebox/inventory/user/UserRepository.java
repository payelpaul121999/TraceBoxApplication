package com.tracebox.inventory.user;

import com.tracebox.inventory.common.enums.RoleName;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    /** Role is fetched eagerly because authorities are built from it during authentication. */
    @EntityGraph(attributePaths = "role")
    Optional<User> findByEmailIgnoreCase(String email);

    @EntityGraph(attributePaths = "role")
    Optional<User> findWithRoleById(Long id);

    boolean existsByEmailIgnoreCase(String email);

    /** Used by the admin bootstrap runner. */
    boolean existsByRole_RoleName(RoleName roleName);
}
