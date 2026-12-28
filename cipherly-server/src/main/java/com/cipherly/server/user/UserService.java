package com.cipherly.server.user;

import com.cipherly.common.user.UserSummary;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class UserService {

    private final UserRepository userRepository;

    public UserService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public UserSummary getUser(UUID userId) {
        return findUser(userId).toSummary();
    }

    public User findUser(UUID userId) {
        return userRepository.findById(userId).orElseThrow(() -> new UserNotFoundException(userId));
    }

    /** Throws if any of the ids does not belong to a registered user. */
    public void requireUsersExist(Collection<UUID> userIds) {
        Set<UUID> found = userRepository.findAllById(userIds).stream().map(User::getId).collect(Collectors.toSet());
        userIds.stream()
                .filter(userId -> !found.contains(userId))
                .findFirst()
                .ifPresent(missing -> {
                    throw new UserNotFoundException(missing);
                });
    }

    /** Finds people to chat with by username or name, leaving out the person searching. */
    public List<UserSummary> search(String query, UUID searcherId) {
        String trimmed = query.trim();
        return userRepository
                .findTop20ByUsernameContainingIgnoreCaseOrNameContainingIgnoreCaseOrderByUsername(trimmed, trimmed)
                .stream()
                .filter(user -> !user.getId().equals(searcherId))
                .map(User::toSummary)
                .toList();
    }
}
