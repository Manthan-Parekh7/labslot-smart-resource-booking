package com.labslot.backend.resource;

import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Application service for managing {@link Resource} lifecycle and queries.
 */
@Service
public class ResourceService {

    private static final int MAX_NAME_LENGTH = 150;

    private final ResourceRepository resourceRepository;

    public ResourceService(ResourceRepository resourceRepository) {
        this.resourceRepository = resourceRepository;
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
        Resource resource = findExistingResource(id);
        resource.setStatus(status);
        return resourceRepository.save(resource);
    }

    private Resource findExistingResource(Long id) {
        if (id == null) {
            throw new IllegalArgumentException("Resource id must not be null");
        }
        return resourceRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(id));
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
