package com.labslot.backend.user;

import java.util.List;
import org.springframework.data.domain.Page;

/**
 * Paginated user list response.
 */
public record UserPageResponse(
        List<UserResponse> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean first,
        boolean last
) {
    public static UserPageResponse from(Page<User> userPage) {
        return new UserPageResponse(
                userPage.getContent().stream().map(UserResponse::from).toList(),
                userPage.getNumber(),
                userPage.getSize(),
                userPage.getTotalElements(),
                userPage.getTotalPages(),
                userPage.isFirst(),
                userPage.isLast()
        );
    }
}
