package com.labslot.backend.resource;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Spring Data JPA repository for {@link Resource} entities.
 */
public interface ResourceRepository extends JpaRepository<Resource, Long> {

    List<Resource> findByStatus(ResourceStatus status);

    List<Resource> findByCategory(ResourceCategory category);

    List<Resource> findByCategoryAndStatus(ResourceCategory category, ResourceStatus status);
}
