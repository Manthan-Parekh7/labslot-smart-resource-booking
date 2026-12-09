package com.labslot.backend.resource;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class ResourcePersistenceTest {

    @PersistenceContext
    private EntityManager entityManager;

    @Test
    void persistsAndRetrievesResourceWithAllMappedFields() {
        Resource resource = new Resource(
                "Optics Lab A",
                ResourceCategory.LAB,
                "Laser bench and interferometer setup",
                ResourceStatus.ACTIVE
        );

        entityManager.persist(resource);
        entityManager.flush();
        Long generatedId = resource.getId();
        entityManager.clear();

        Resource retrieved = entityManager.find(Resource.class, generatedId);

        assertThat(retrieved).isNotNull();
        assertThat(retrieved.getId()).isEqualTo(generatedId).isPositive();
        assertThat(retrieved.getName()).isEqualTo("Optics Lab A");
        assertThat(retrieved.getCategory()).isEqualTo(ResourceCategory.LAB);
        assertThat(retrieved.getDescription()).isEqualTo("Laser bench and interferometer setup");
        assertThat(retrieved.getStatus()).isEqualTo(ResourceStatus.ACTIVE);
        assertThat(retrieved.getCreatedAt()).isNotNull();
        assertThat(retrieved.getUpdatedAt()).isNotNull();

        Object[] rawEnumValues = (Object[]) entityManager
                .createNativeQuery("SELECT category, status FROM resources WHERE id = :id")
                .setParameter("id", generatedId)
                .getSingleResult();
        assertThat(rawEnumValues[0]).isEqualTo("LAB");
        assertThat(rawEnumValues[1]).isEqualTo("ACTIVE");
    }

    @Test
    void updatesUpdatedAtWithoutChangingCreatedAt() {
        Resource resource = new Resource(
                "4K Projector Unit 3",
                ResourceCategory.PROJECTOR,
                "Auditorium mobile projector"
        );

        entityManager.persist(resource);
        entityManager.flush();
        Long generatedId = resource.getId();
        entityManager.clear();

        Resource persisted = entityManager.find(Resource.class, generatedId);
        assertThat(persisted).isNotNull();
        Instant originalCreatedAt = persisted.getCreatedAt();
        Instant originalUpdatedAt = persisted.getUpdatedAt();

        persisted.setStatus(ResourceStatus.MAINTENANCE);
        persisted.setDescription("Lamp replacement in progress");
        entityManager.flush();
        entityManager.clear();

        Resource updated = entityManager.find(Resource.class, generatedId);

        assertThat(updated).isNotNull();
        assertThat(updated.getStatus()).isEqualTo(ResourceStatus.MAINTENANCE);
        assertThat(updated.getDescription()).isEqualTo("Lamp replacement in progress");
        assertThat(updated.getCreatedAt()).isEqualTo(originalCreatedAt);
        assertThat(updated.getUpdatedAt()).isAfterOrEqualTo(originalUpdatedAt);
    }
}
