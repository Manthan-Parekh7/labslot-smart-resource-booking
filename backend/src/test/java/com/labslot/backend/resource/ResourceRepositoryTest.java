package com.labslot.backend.resource;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class ResourceRepositoryTest {

    @Autowired
    private ResourceRepository resourceRepository;

    @PersistenceContext
    private EntityManager entityManager;

    @Test
    void filtersResourcesByCategoryAndStatus() {
        Resource activeLab = resourceRepository.save(new Resource(
                "Chemistry Lab 1",
                ResourceCategory.LAB,
                "Fume hood bench",
                ResourceStatus.ACTIVE
        ));
        Resource maintenanceLab = resourceRepository.save(new Resource(
                "Chemistry Lab 2",
                ResourceCategory.LAB,
                "Calibration in progress",
                ResourceStatus.MAINTENANCE
        ));
        Resource activeProjector = resourceRepository.save(new Resource(
                "Lecture Projector A",
                ResourceCategory.PROJECTOR,
                "HDMI projector",
                ResourceStatus.ACTIVE
        ));
        resourceRepository.flush();
        entityManager.clear();

        List<Resource> activeResources = resourceRepository.findByStatus(ResourceStatus.ACTIVE);
        assertThat(activeResources)
                .extracting(Resource::getId)
                .contains(activeLab.getId(), activeProjector.getId())
                .doesNotContain(maintenanceLab.getId());

        List<Resource> labResources = resourceRepository.findByCategory(ResourceCategory.LAB);
        assertThat(labResources)
                .extracting(Resource::getId)
                .contains(activeLab.getId(), maintenanceLab.getId())
                .doesNotContain(activeProjector.getId());

        List<Resource> activeLabs = resourceRepository.findByCategoryAndStatus(
                ResourceCategory.LAB,
                ResourceStatus.ACTIVE
        );
        assertThat(activeLabs)
                .extracting(Resource::getId)
                .contains(activeLab.getId())
                .doesNotContain(maintenanceLab.getId(), activeProjector.getId());
    }
}
