package com.cipherly.server.user;

import com.cipherly.common.user.UserSummary;
import com.cipherly.server.security.CurrentUserId;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping("/me")
    public UserSummary getMe(@CurrentUserId UUID userId) {
        return userService.getUser(userId);
    }

    @GetMapping("/search")
    public List<UserSummary> search(@RequestParam("q") @Size(min = 2, max = 50) String query,
                                    @CurrentUserId UUID userId) {
        return userService.search(query, userId);
    }
}
