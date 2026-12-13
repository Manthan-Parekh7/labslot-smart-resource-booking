package com.labslot.backend.resource;

import java.util.List;
import org.springframework.data.domain.Page;

/**
 * Paginated resource list response.
 */
public record ResourcePageResponse(
        List<ResourceResponse> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean first,
        boolean last
) {
    public static ResourcePageResponse from(Page<Resource> resourcePage) {
        return new ResourcePageResponse(
                resourcePage.getContent().stream().map(ResourceResponse::from).toList(),
                resourcePage.getNumber(),
                resourcePage.getSize(),
                resourcePage.getTotalElements(),
                resourcePage.getTotalPages(),
                resourcePage.isFirst(),
                resourcePage.isLast()
        );
    }
}
