package com.labslot.backend.resource;

import com.labslot.backend.booking.BookingRepository;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Application service for managing {@link Resource} lifecycle and queries.
 */
@Service
public class ResourceService {

    static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_NAME_LENGTH = 150;
    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of(
            "id", "name", "category", "status", "createdAt", "updatedAt"
    );

    private final ResourceRepository resourceRepository;
    private final BookingRepository bookingRepository;

    public ResourceService(
            ResourceRepository resourceRepository,
            BookingRepository bookingRepository
    ) {
        this.resourceRepository = resourceRepository;
        this.bookingRepository = bookingRepository;
    }

    @Transactional
    public Resource createResource(String name, ResourceCategory category, String description) {
        validateResourceDetails(name, category);
        Resource resource = new Resource(name, category, description);
        return resourceRepository.save(resource);
    }

    @Transactional(readOnly = true)
    public Resource getResourceById(Long id) {
        return findExistingResource(id);
    }

    @Transactional(readOnly = true)
    public ResourceResponse getResourceForViewer(Long id, boolean isAdmin) {
        Resource resource = findExistingResource(id);
        if (!isAdmin && resource.getStatus() != ResourceStatus.ACTIVE) {
            throw new ResourceNotFoundException(id);
        }
        return ResourceResponse.from(resource);
    }

    @Transactional(readOnly = true)
    public ResourceAvailabilityResponse checkAvailability(
            Long resourceId,
            Instant startTime,
            Instant endTime,
            boolean isAdmin
    ) {
        if (startTime == null || endTime == null) {
            throw new IllegalArgumentException("startTime and endTime must not be null");
        }
        if (!startTime.isBefore(endTime)) {
            throw new IllegalArgumentException("startTime must be strictly before endTime");
        }
        Resource resource = findExistingResource(resourceId);
        if (!isAdmin && resource.getStatus() != ResourceStatus.ACTIVE) {
            throw new ResourceNotFoundException(resourceId);
        }
        if (resource.getStatus() == ResourceStatus.MAINTENANCE) {
            return ResourceAvailabilityResponse.unavailable(
                    resourceId, startTime, endTime, ResourceAvailabilityReason.RESOURCE_MAINTENANCE
            );
        }
        if (resource.getStatus() == ResourceStatus.INACTIVE) {
            return ResourceAvailabilityResponse.unavailable(
                    resourceId, startTime, endTime, ResourceAvailabilityReason.RESOURCE_INACTIVE
            );
        }
        boolean overlapping = bookingRepository.existsOverlappingConfirmedBooking(
                resourceId, startTime, endTime
        );
        if (overlapping) {
            return ResourceAvailabilityResponse.unavailable(
                    resourceId, startTime, endTime, ResourceAvailabilityReason.TIME_SLOT_UNAVAILABLE
            );
        }
        return ResourceAvailabilityResponse.available(resourceId, startTime, endTime);
    }

    @Transactional(readOnly = true)
    public List<Resource> listResources(ResourceCategory category, ResourceStatus status) {
        if (category != null && status != null) {
            return resourceRepository.findByCategoryAndStatus(category, status);
        }
        if (category != null) {
            return resourceRepository.findByCategory(category);
        }
        if (status != null) {
            return resourceRepository.findByStatus(status);
        }
        return resourceRepository.findAll();
    }

    @Transactional(readOnly = true)
    public ResourcePageResponse listResourcesPage(boolean isAdmin, int page, int size, Sort sort) {
        Pageable pageable = buildValidatedPageable(page, size, sort);
        Page<Resource> resources = isAdmin
                ? resourceRepository.findAll(pageable)
                : resourceRepository.findByStatus(ResourceStatus.ACTIVE, pageable);
        return ResourcePageResponse.from(resources);
    }

    @Transactional
    public Resource updateResourceDetails(
            Long id,
            String name,
            ResourceCategory category,
            String description
    ) {
        validateResourceDetails(name, category);
        Resource resource = findExistingResource(id);
        resource.setName(name);
        resource.setCategory(category);
        resource.setDescription(description);
        return resourceRepository.save(resource);
    }

    @Transactional
    public Resource updateResourceStatus(Long id, ResourceStatus status) {
        if (status == null) {
            throw new IllegalArgumentException("Resource status must not be null");
        }
        if (id == null || id <= 0) {
            throw new IllegalArgumentException("Resource id must be positive");
        }
        // Acquire the same pessimistic write lock used by booking creation so status
        // transitions and booking creation serialize on the resource row.
        Resource resource = resourceRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException(id));
        resource.setStatus(status);
        return resourceRepository.save(resource);
    }

    private Resource findExistingResource(Long id) {
        if (id == null || id <= 0) {
            throw new IllegalArgumentException("Resource id must be positive");
        }
        return resourceRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(id));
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

    private void validateResourceDetails(String name, ResourceCategory category) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Resource name must not be null or blank");
        }
        if (name.length() > MAX_NAME_LENGTH) {
            throw new IllegalArgumentException(
                    "Resource name must not exceed " + MAX_NAME_LENGTH + " characters"
            );
        }
        if (category == null) {
            throw new IllegalArgumentException("Resource category must not be null");
        }
    }
}
