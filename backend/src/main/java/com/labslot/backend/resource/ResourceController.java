package com.labslot.backend.resource;

import jakarta.validation.Valid;
import java.time.Instant;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST endpoints for resource discovery and administrator management.
 */
@RestController
@RequestMapping("/api/v1/resources")
public class ResourceController {

    private static final String ADMIN_AUTHORITY = "ROLE_ADMIN";

    private final ResourceService resourceService;

    public ResourceController(ResourceService resourceService) {
        this.resourceService = resourceService;
    }

    @GetMapping
    public ResponseEntity<ResourcePageResponse> listResources(
            Authentication authentication,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "createdAt,desc") String sort
    ) {
        Sort parsedSort = parseSort(sort);
        return ResponseEntity.ok(
                resourceService.listResourcesPage(isAdmin(authentication), page, size, parsedSort)
        );
    }

    @GetMapping("/{id}")
    public ResponseEntity<ResourceResponse> getResourceById(
            @PathVariable Long id,
            Authentication authentication
    ) {
        return ResponseEntity.ok(resourceService.getResourceForViewer(id, isAdmin(authentication)));
    }

    @GetMapping("/{id}/availability")
    public ResponseEntity<ResourceAvailabilityResponse> getResourceAvailability(
            @PathVariable Long id,
            @RequestParam Instant startTime,
            @RequestParam Instant endTime,
            Authentication authentication
    ) {
        return ResponseEntity.ok(
                resourceService.checkAvailability(id, startTime, endTime, isAdmin(authentication))
        );
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ResourceResponse> createResource(
            @Valid @RequestBody CreateResourceRequest request
    ) {
        Resource created = resourceService.createResource(
                request.name(),
                request.category(),
                request.description()
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(ResourceResponse.from(created));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ResourceResponse> updateResource(
            @PathVariable Long id,
            @Valid @RequestBody UpdateResourceRequest request
    ) {
        Resource updated = resourceService.updateResourceDetails(
                id,
                request.name(),
                request.category(),
                request.description()
        );
        return ResponseEntity.ok(ResourceResponse.from(updated));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ResourceResponse> updateResourceStatus(
            @PathVariable Long id,
            @Valid @RequestBody UpdateResourceStatusRequest request
    ) {
        Resource updated = resourceService.updateResourceStatus(id, request.status());
        return ResponseEntity.ok(ResourceResponse.from(updated));
    }

    private boolean isAdmin(Authentication authentication) {
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(authority -> ADMIN_AUTHORITY.equals(authority.getAuthority()));
    }

    private Sort parseSort(String sortParam) {
        if (sortParam == null || sortParam.isBlank()) {
            return Sort.unsorted();
        }
        String[] parts = sortParam.split(",", -1);
        if (parts.length > 2 || parts[0].isBlank()) {
            throw new IllegalArgumentException("Invalid sort parameter format");
        }
        String field = parts[0].trim();
        Sort.Direction direction = Sort.Direction.DESC;
        if (parts.length == 2) {
            String dir = parts[1].trim();
            if ("asc".equalsIgnoreCase(dir)) {
                direction = Sort.Direction.ASC;
            } else if ("desc".equalsIgnoreCase(dir)) {
                direction = Sort.Direction.DESC;
            } else {
                throw new IllegalArgumentException("Invalid sort direction: " + dir);
            }
        }
        return Sort.by(direction, field);
    }
}
