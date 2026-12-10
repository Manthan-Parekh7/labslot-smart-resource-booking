package com.labslot.backend.resource;

import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Application service for managing {@link Resource} lifecycle and queries.
 */
@Service
public class ResourceService {

    private final ResourceRepository resourceRepository;

    public ResourceService(ResourceRepository resourceRepository) {
        this.resourceRepository = resourceRepository;
    }

    @Transactional
    public Resource createResource(String name, ResourceCategory category, String description) {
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
        Resource resource = findExistingResource(id);
        resource.setName(name);
        resource.setCategory(category);
        resource.setDescription(description);
        return resourceRepository.save(resource);
    }

    @Transactional
    public Resource updateResourceStatus(Long id, ResourceStatus status) {
        Objects.requireNonNull(status, "status must not be null");
        Resource resource = findExistingResource(id);
        resource.setStatus(status);
        return resourceRepository.save(resource);
    }

    private Resource findExistingResource(Long id) {
        Objects.requireNonNull(id, "id must not be null");
        return resourceRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(id));
    }
}
