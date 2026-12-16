package com.labslot.backend.user;

import java.util.List;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Application service for administrator user management with pessimistic last-admin locking.
 */
@Service
public class UserService {

    static final int MAX_PAGE_SIZE = 100;
    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of(
            "id", "name", "email", "role", "enabled", "createdAt"
    );

    private final UserRepository userRepository;

    public UserService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public UserPageResponse listUsers(int page, int size, Sort sort) {
        Pageable pageable = buildValidatedPageable(page, size, sort);
        Page<User> users = userRepository.findAll(pageable);
        return UserPageResponse.from(users);
    }

    @Transactional(readOnly = true)
    public UserResponse getUserById(Long userId) {
        validatePositiveId(userId, "User id must be positive");
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new UserNotFoundException(userId));
        return UserResponse.from(user);
    }

    @Transactional
    public UserResponse changeUserRole(Long actorUserId, Long targetUserId, UserRole newRole) {
        validatePositiveId(actorUserId, "Actor user id must be positive");
        validatePositiveId(targetUserId, "Target user id must be positive");
        if (newRole == null) {
            throw new IllegalArgumentException("Role must not be null");
        }
        if (actorUserId.equals(targetUserId) && newRole != UserRole.ADMIN) {
            throw new UserManagementConflictException(
                    "Administrators cannot demote their own account"
            );
        }

        // Lock all active ADMIN rows in deterministic ID order first to prevent concurrent
        // operations from bypassing the last-active-ADMIN invariant or deadlocking.
        List<User> activeAdmins = userRepository.findActiveAdminsForUpdate();
        User target = findLockedTargetUser(activeAdmins, targetUserId);

        if (target.getRole() == UserRole.ADMIN && target.isEnabled() && newRole != UserRole.ADMIN) {
            if (activeAdmins.size() <= 1) {
                throw new UserManagementConflictException(
                        "Cannot demote the last active administrator"
                );
            }
        }

        target.setRole(newRole);
        return UserResponse.from(userRepository.saveAndFlush(target));
    }

    @Transactional
    public UserResponse updateUserStatus(Long actorUserId, Long targetUserId, boolean enabled) {
        validatePositiveId(actorUserId, "Actor user id must be positive");
        validatePositiveId(targetUserId, "Target user id must be positive");
        if (!enabled && actorUserId.equals(targetUserId)) {
            throw new UserManagementConflictException(
                    "Administrators cannot deactivate their own account"
            );
        }

        List<User> activeAdmins = userRepository.findActiveAdminsForUpdate();
        User target = findLockedTargetUser(activeAdmins, targetUserId);

        if (!enabled && target.getRole() == UserRole.ADMIN && target.isEnabled()) {
            if (activeAdmins.size() <= 1) {
                throw new UserManagementConflictException(
                        "Cannot deactivate the last active administrator"
                );
            }
        }

        target.setEnabled(enabled);
        return UserResponse.from(userRepository.saveAndFlush(target));
    }

    private User findLockedTargetUser(List<User> activeAdmins, Long targetUserId) {
        return activeAdmins.stream()
                .filter(admin -> admin.getId().equals(targetUserId))
                .findFirst()
                .orElseGet(() -> userRepository.findByIdForUpdate(targetUserId)
                        .orElseThrow(() -> new UserNotFoundException(targetUserId)));
    }

    private Pageable buildValidatedPageable(int page, int size, Sort sort) {
        if (page < 0) {
            throw new IllegalArgumentException("page must be greater than or equal to 0");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("size must be between 1 and " + MAX_PAGE_SIZE);
        }
        Sort effectiveSort = (sort == null || sort.isUnsorted())
                ? Sort.by(Sort.Direction.DESC, "createdAt")
                : sort;
        for (Sort.Order order : effectiveSort) {
            if (!ALLOWED_SORT_FIELDS.contains(order.getProperty())) {
                throw new IllegalArgumentException("Unsupported sort field: " + order.getProperty());
            }
        }
        return PageRequest.of(page, size, effectiveSort);
    }

    private void validatePositiveId(Long id, String message) {
        if (id == null || id <= 0) {
            throw new IllegalArgumentException(message);
        }
    }
}
