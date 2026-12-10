package com.labslot.backend.resource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class ResourceServiceTest {

    @Autowired
    private ResourceService resourceService;

    @PersistenceContext
    private EntityManager entityManager;

    @Test
    void createsResourceWithDefaultActiveStatusAndRetrievesById() {
        Resource created = resourceService.createResource(
                "Electron Microscopy Suite",
                ResourceCategory.LAB,
                "TEM workstation"
        );
        entityManager.flush();
        entityManager.clear();

        Resource retrieved = resourceService.getResourceById(created.getId());

        assertThat(retrieved.getId()).isEqualTo(created.getId()).isPositive();
        assertThat(retrieved.getName()).isEqualTo("Electron Microscopy Suite");
        assertThat(retrieved.getCategory()).isEqualTo(ResourceCategory.LAB);
        assertThat(retrieved.getDescription()).isEqualTo("TEM workstation");
        assertThat(retrieved.getStatus()).isEqualTo(ResourceStatus.ACTIVE);
        assertThat(retrieved.getCreatedAt()).isNotNull();
        assertThat(retrieved.getUpdatedAt()).isNotNull();
    }

    @Test
    void throwsResourceNotFoundExceptionForMissingId() {
        long missingId = 999_999L;

        assertThatThrownBy(() -> resourceService.getResourceById(missingId))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining(String.valueOf(missingId));
    }

    @Test
    void listsResourcesWithOptionalCategoryAndStatusFilters() {
        Resource activeLab = resourceService.createResource("Lab Alpha", ResourceCategory.LAB, "Wet lab");
        Resource maintenanceLab = resourceService.createResource("Lab Beta", ResourceCategory.LAB, "Cleanroom");
        resourceService.updateResourceStatus(maintenanceLab.getId(), ResourceStatus.MAINTENANCE);
        Resource activeCamera = resourceService.createResource("High-Speed Camera", ResourceCategory.CAMERA, "1000fps");
        entityManager.flush();
        entityManager.clear();

        List<Resource> all = resourceService.listResources(null, null);
        assertThat(all)
                .extracting(Resource::getId)
                .contains(activeLab.getId(), maintenanceLab.getId(), activeCamera.getId());

        List<Resource> labs = resourceService.listResources(ResourceCategory.LAB, null);
        assertThat(labs)
                .extracting(Resource::getId)
                .contains(activeLab.getId(), maintenanceLab.getId())
                .doesNotContain(activeCamera.getId());

        List<Resource> maintenance = resourceService.listResources(null, ResourceStatus.MAINTENANCE);
        assertThat(maintenance)
                .extracting(Resource::getId)
                .contains(maintenanceLab.getId())
                .doesNotContain(activeLab.getId(), activeCamera.getId());

        List<Resource> activeLabs = resourceService.listResources(ResourceCategory.LAB, ResourceStatus.ACTIVE);
        assertThat(activeLabs)
                .extracting(Resource::getId)
                .contains(activeLab.getId())
                .doesNotContain(maintenanceLab.getId(), activeCamera.getId());
    }

    @Test
    void updatesResourceDetailsAndRefreshesUpdatedAtOnly() throws InterruptedException {
        Resource created = resourceService.createResource(
                "3D Printer Pro",
                ResourceCategory.OTHER,
                "Initial description"
        );
        entityManager.flush();
        entityManager.clear();

        Resource persisted = resourceService.getResourceById(created.getId());
        Instant originalCreatedAt = persisted.getCreatedAt();
        Instant originalUpdatedAt = persisted.getUpdatedAt();

        Thread.sleep(2);

        resourceService.updateResourceDetails(
                created.getId(),
                "3D Printer Pro XL",
                ResourceCategory.LAB,
                "Updated enclosure and bed"
        );
        entityManager.flush();
        entityManager.clear();

        Resource updated = resourceService.getResourceById(created.getId());
        assertThat(updated.getName()).isEqualTo("3D Printer Pro XL");
        assertThat(updated.getCategory()).isEqualTo(ResourceCategory.LAB);
        assertThat(updated.getDescription()).isEqualTo("Updated enclosure and bed");
        assertThat(updated.getCreatedAt()).isEqualTo(originalCreatedAt);
        assertThat(updated.getUpdatedAt()).isAfter(originalUpdatedAt);
    }

    @Test
    void updatesResourceStatusAndRejectsMissingResource() {
        Resource created = resourceService.createResource(
                "Portable Scope",
                ResourceCategory.OTHER,
                "Oscilloscope"
        );

        Resource updated = resourceService.updateResourceStatus(created.getId(), ResourceStatus.INACTIVE);
        entityManager.flush();
        entityManager.clear();

        Resource reloaded = resourceService.getResourceById(updated.getId());
        assertThat(reloaded.getStatus()).isEqualTo(ResourceStatus.INACTIVE);

        assertThatThrownBy(() -> resourceService.updateResourceStatus(999_999L, ResourceStatus.ACTIVE))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("999999");
    }

    @Test
    void rejectsInvalidInputsOnCreate() {
        String tooLongName = "a".repeat(151);

        assertThatThrownBy(() -> resourceService.createResource(null, ResourceCategory.LAB, "desc"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("name");

        assertThatThrownBy(() -> resourceService.createResource("   ", ResourceCategory.LAB, "desc"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("name");

        assertThatThrownBy(() -> resourceService.createResource(tooLongName, ResourceCategory.LAB, "desc"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("150");

        assertThatThrownBy(() -> resourceService.createResource("Valid Name", null, "desc"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("category");
    }

    @Test
    void rejectsInvalidInputsOnUpdateWithoutModifyingPersistedResource() {
        Resource created = resourceService.createResource(
                "Original Lab",
                ResourceCategory.LAB,
                "Original description"
        );
        entityManager.flush();
        entityManager.clear();

        String tooLongName = "b".repeat(151);

        assertThatThrownBy(() -> resourceService.updateResourceDetails(
                created.getId(), null, ResourceCategory.CAMERA, "New desc"
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("name");

        assertThatThrownBy(() -> resourceService.updateResourceDetails(
                created.getId(), " \t\n ", ResourceCategory.CAMERA, "New desc"
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("name");

        assertThatThrownBy(() -> resourceService.updateResourceDetails(
                created.getId(), tooLongName, ResourceCategory.CAMERA, "New desc"
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("150");

        assertThatThrownBy(() -> resourceService.updateResourceDetails(
                created.getId(), "Updated Lab", null, "New desc"
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("category");

        assertThatThrownBy(() -> resourceService.updateResourceStatus(created.getId(), null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("status");

        entityManager.flush();
        entityManager.clear();

        Resource reloaded = resourceService.getResourceById(created.getId());
        assertThat(reloaded.getName()).isEqualTo("Original Lab");
        assertThat(reloaded.getCategory()).isEqualTo(ResourceCategory.LAB);
        assertThat(reloaded.getDescription()).isEqualTo("Original description");
        assertThat(reloaded.getStatus()).isEqualTo(ResourceStatus.ACTIVE);
    }
}
