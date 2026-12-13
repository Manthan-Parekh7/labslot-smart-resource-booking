package com.labslot.backend.resource;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Spring Data JPA repository for {@link Resource} entities.
 */
public interface ResourceRepository extends JpaRepository<Resource, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM Resource r WHERE r.id = :id")
    Optional<Resource> findByIdForUpdate(@Param("id") Long id);

    Page<Resource> findByStatus(ResourceStatus status, Pageable pageable);

    List<Resource> findByStatus(ResourceStatus status);

    List<Resource> findByCategory(ResourceCategory category);

    List<Resource> findByCategoryAndStatus(ResourceCategory category, ResourceStatus status);
}
