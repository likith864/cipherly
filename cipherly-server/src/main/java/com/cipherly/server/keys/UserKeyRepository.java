package com.cipherly.server.keys;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserKeyRepository extends JpaRepository<UserKey, UUID> {
}
