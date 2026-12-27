package com.cipherly.server.user;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data writes the SQL for each method from its name. */
public interface UserRepository extends JpaRepository<User, UUID> {

    boolean existsByUsername(String username);

    boolean existsByEmail(String email);

    Optional<User> findByEmail(String email);

    List<User> findTop20ByUsernameContainingIgnoreCaseOrNameContainingIgnoreCaseOrderByUsername(
            String usernamePart, String namePart);
}
