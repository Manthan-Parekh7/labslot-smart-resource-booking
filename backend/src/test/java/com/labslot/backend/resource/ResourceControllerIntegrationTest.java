package com.labslot.backend.resource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.labslot.backend.auth.JwtTokenService;
import com.labslot.backend.booking.Booking;
import com.labslot.backend.booking.BookingRepository;
import com.labslot.backend.booking.BookingStatus;
import com.labslot.backend.user.User;
import com.labslot.backend.user.UserRepository;
import com.labslot.backend.user.UserRole;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class ResourceControllerIntegrationTest {

    private static final Instant START = Instant.parse("2027-03-10T09:00:00Z");
    private static final Instant END = Instant.parse("2027-03-10T11:00:00Z");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JwtTokenService jwtTokenService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ResourceRepository resourceRepository;

    @Autowired
    private BookingRepository bookingRepository;

    private final List<Long> createdBookingIds = new ArrayList<>();
    private final List<Long> createdResourceIds = new ArrayList<>();
    private final List<Long> createdUserIds = new ArrayList<>();

    @AfterEach
    void cleanup() {
        if (!createdBookingIds.isEmpty()) {
            bookingRepository.deleteAllByIdInBatch(createdBookingIds);
            createdBookingIds.clear();
        }
        if (!createdResourceIds.isEmpty()) {
            resourceRepository.deleteAllByIdInBatch(createdResourceIds);
            createdResourceIds.clear();
        }
        if (!createdUserIds.isEmpty()) {
            userRepository.deleteAllByIdInBatch(createdUserIds);
            createdUserIds.clear();
        }
    }

    @Test
    void enforcesRoleBasedVisibilityOnListAndByIdWithPaginationAndSortValidation() throws Exception {
        User student = createUser("res-vis-student", UserRole.STUDENT);
        User faculty = createUser("res-vis-faculty", UserRole.FACULTY);
        User admin = createUser("res-vis-admin", UserRole.ADMIN);

        Resource active = createResource("Vis Active Lab", ResourceCategory.LAB, ResourceStatus.ACTIVE);
        Resource maintenance = createResource("Vis Maint Lab", ResourceCategory.LAB, ResourceStatus.MAINTENANCE);
        Resource inactive = createResource("Vis Inactive Lab", ResourceCategory.CAMERA, ResourceStatus.INACTIVE);

        // Student sees only ACTIVE resources
        mockMvc.perform(get("/api/v1/resources")
                        .param("page", "0")
                        .param("size", "100")
                        .header(HttpHeaders.AUTHORIZATION, bearer(student)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(100))
                .andExpect(jsonPath("$.content[?(@.id == %d)]".formatted(active.getId())).exists())
                .andExpect(jsonPath("$.content[?(@.id == %d)]".formatted(maintenance.getId())).doesNotExist())
                .andExpect(jsonPath("$.content[?(@.id == %d)]".formatted(inactive.getId())).doesNotExist());

        // Faculty sees only ACTIVE resources
        mockMvc.perform(get("/api/v1/resources")
                        .param("page", "0")
                        .param("size", "100")
                        .header(HttpHeaders.AUTHORIZATION, bearer(faculty)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.id == %d)]".formatted(active.getId())).exists())
                .andExpect(jsonPath("$.content[?(@.id == %d)]".formatted(maintenance.getId())).doesNotExist())
                .andExpect(jsonPath("$.content[?(@.id == %d)]".formatted(inactive.getId())).doesNotExist());

        // Admin sees all statuses
        mockMvc.perform(get("/api/v1/resources")
                        .param("page", "0")
                        .param("size", "100")
                        .param("sort", "name,asc")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.id == %d)]".formatted(active.getId())).exists())
                .andExpect(jsonPath("$.content[?(@.id == %d)]".formatted(maintenance.getId())).exists())
                .andExpect(jsonPath("$.content[?(@.id == %d)]".formatted(inactive.getId())).exists());

        // Get by ID visibility
        mockMvc.perform(get("/api/v1/resources/{id}", active.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(student)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(active.getId()))
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        mockMvc.perform(get("/api/v1/resources/{id}", maintenance.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(student)))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/v1/resources/{id}", inactive.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(faculty)))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/v1/resources/{id}", maintenance.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("MAINTENANCE"));

        mockMvc.perform(get("/api/v1/resources/{id}", inactive.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("INACTIVE"));

        mockMvc.perform(get("/api/v1/resources/{id}", 999_999L)
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(status().isNotFound());

        // Invalid pagination and sort -> 400
        mockMvc.perform(get("/api/v1/resources")
                        .param("page", "-1")
                        .header(HttpHeaders.AUTHORIZATION, bearer(student)))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/v1/resources")
                        .param("size", "0")
                        .header(HttpHeaders.AUTHORIZATION, bearer(student)))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/v1/resources")
                        .param("size", "101")
                        .header(HttpHeaders.AUTHORIZATION, bearer(student)))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/v1/resources")
                        .param("sort", "nonExistentField,asc")
                        .header(HttpHeaders.AUTHORIZATION, bearer(student)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void allowsAdminToCreateResourceAndRejectsNonAdminsAndInvalidPayloads() throws Exception {
        User student = createUser("res-create-student", UserRole.STUDENT);
        User faculty = createUser("res-create-faculty", UserRole.FACULTY);
        User admin = createUser("res-create-admin", UserRole.ADMIN);

        String validBody = """
                {
                  "name": "Optics Bench A",
                  "category": "LAB",
                  "description": "Vibration-isolated optics table"
                }
                """;

        // Non-admins receive 403
        mockMvc.perform(post("/api/v1/resources")
                        .header(HttpHeaders.AUTHORIZATION, bearer(student))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validBody))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/resources")
                        .header(HttpHeaders.AUTHORIZATION, bearer(faculty))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validBody))
                .andExpect(status().isForbidden());

        // Admin creates -> 201 with ACTIVE status
        MvcResult result = mockMvc.perform(post("/api/v1/resources")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.name").value("Optics Bench A"))
                .andExpect(jsonPath("$.category").value("LAB"))
                .andExpect(jsonPath("$.description").value("Vibration-isolated optics table"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.createdAt").isNotEmpty())
                .andExpect(jsonPath("$.updatedAt").isNotEmpty())
                .andReturn();

        JsonNode created = objectMapper.readTree(result.getResponse().getContentAsString());
        createdResourceIds.add(created.get("id").longValue());

        // Missing required fields -> 400
        mockMvc.perform(post("/api/v1/resources")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "   ",
                                  "category": "LAB"
                                }
                                """))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/v1/resources")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "No Category Resource"
                                }
                                """))
                .andExpect(status().isBadRequest());

        // Invalid category -> 400
        mockMvc.perform(post("/api/v1/resources")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Bad Category Resource",
                                  "category": "TELESCOPE"
                                }
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void updatesMetadataWithoutChangingStatusOrCreatedAtAndEnforcesAdminAccess() throws Exception {
        User student = createUser("res-upd-student", UserRole.STUDENT);
        User faculty = createUser("res-upd-faculty", UserRole.FACULTY);
        User admin = createUser("res-upd-admin", UserRole.ADMIN);
        Resource resource = createResource("Original Name", ResourceCategory.LAB, ResourceStatus.ACTIVE);
        Instant originalCreatedAt = resourceRepository.findById(resource.getId()).orElseThrow().getCreatedAt();

        String updatePayload = """
                {
                  "name": "Updated Name",
                  "category": "PROJECTOR",
                  "description": "4K laser projector",
                  "status": "INACTIVE"
                }
                """;

        // Non-admins -> 403
        mockMvc.perform(put("/api/v1/resources/{id}", resource.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(student))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updatePayload))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/v1/resources/{id}", resource.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(faculty))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updatePayload))
                .andExpect(status().isForbidden());

        // Admin updates metadata; status remains ACTIVE and createdAt unchanged
        mockMvc.perform(put("/api/v1/resources/{id}", resource.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updatePayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(resource.getId()))
                .andExpect(jsonPath("$.name").value("Updated Name"))
                .andExpect(jsonPath("$.category").value("PROJECTOR"))
                .andExpect(jsonPath("$.description").value("4K laser projector"))
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        Resource reloaded = resourceRepository.findById(resource.getId()).orElseThrow();
        assertThat(reloaded.getStatus()).isEqualTo(ResourceStatus.ACTIVE);
        assertThat(reloaded.getCreatedAt()).isEqualTo(originalCreatedAt);

        // Missing resource -> 404
        mockMvc.perform(put("/api/v1/resources/{id}", 999_999L)
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updatePayload))
                .andExpect(status().isNotFound());
    }

    @Test
    void changesStatusWithAdminAuthorizationAndBlocksNewBookingsWhilePreservingExistingBookings() throws Exception {
        User student = createUser("res-status-student", UserRole.STUDENT);
        User faculty = createUser("res-status-faculty", UserRole.FACULTY);
        User admin = createUser("res-status-admin", UserRole.ADMIN);
        Resource resource = createResource("Status Lab", ResourceCategory.LAB, ResourceStatus.ACTIVE);
        Booking existingBooking = bookingRepository.saveAndFlush(new Booking(student, resource, START, END));
        createdBookingIds.add(existingBooking.getId());

        // Non-admins -> 403
        mockMvc.perform(patch("/api/v1/resources/{id}/status", resource.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(student))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "status": "MAINTENANCE" }
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/v1/resources/{id}/status", resource.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(faculty))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "status": "INACTIVE" }
                                """))
                .andExpect(status().isForbidden());

        // Invalid status -> 400
        mockMvc.perform(patch("/api/v1/resources/{id}/status", resource.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "status": "BROKEN" }
                                """))
                .andExpect(status().isBadRequest());

        // Missing resource -> 404
        mockMvc.perform(patch("/api/v1/resources/{id}/status", 999_999L)
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "status": "MAINTENANCE" }
                                """))
                .andExpect(status().isNotFound());

        // Admin moves resource to MAINTENANCE
        mockMvc.perform(patch("/api/v1/resources/{id}/status", resource.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "status": "MAINTENANCE" }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("MAINTENANCE"));

        // Reflected in admin read, hidden from student read
        mockMvc.perform(get("/api/v1/resources/{id}", resource.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("MAINTENANCE"));

        mockMvc.perform(get("/api/v1/resources/{id}", resource.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(student)))
                .andExpect(status().isNotFound());

        // New booking rejected while MAINTENANCE -> 409
        String bookingRequest = """
                {
                  "resourceId": %d,
                  "startTime": "2027-03-11T09:00:00Z",
                  "endTime": "2027-03-11T10:00:00Z"
                }
                """.formatted(resource.getId());

        mockMvc.perform(post("/api/v1/bookings")
                        .header(HttpHeaders.AUTHORIZATION, bearer(student))
                        .header("Idempotency-Key", "maint-check-" + System.nanoTime())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingRequest))
                .andExpect(status().isConflict());

        // Admin moves resource to INACTIVE
        mockMvc.perform(patch("/api/v1/resources/{id}/status", resource.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "status": "INACTIVE" }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("INACTIVE"));

        // New booking rejected while INACTIVE -> 409
        mockMvc.perform(post("/api/v1/bookings")
                        .header(HttpHeaders.AUTHORIZATION, bearer(student))
                        .header("Idempotency-Key", "inactive-check-" + System.nanoTime())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingRequest))
                .andExpect(status().isConflict());

        // Existing booking remains intact and CONFIRMED
        Booking persistedBooking = bookingRepository.findById(existingBooking.getId()).orElseThrow();
        assertThat(persistedBooking.getStatus()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(persistedBooking.getCancelledAt()).isNull();
    }

    @Test
    void rejectsUnauthenticatedRequests() throws Exception {
        mockMvc.perform(get("/api/v1/resources"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/resources/1"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/resources")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "name": "Unauth", "category": "LAB" }
                                """))
                .andExpect(status().isUnauthorized());
    }

    private String bearer(User user) {
        return "Bearer " + jwtTokenService.issueToken(user).tokenValue();
    }

    private User createUser(String prefix, UserRole role) {
        User user = userRepository.saveAndFlush(new User(
                "Test User",
                prefix + "." + System.nanoTime() + "@example.edu",
                "placeholder-password-hash",
                role
        ));
        createdUserIds.add(user.getId());
        return user;
    }

    private Resource createResource(String name, ResourceCategory category, ResourceStatus status) {
        Resource resource = resourceRepository.saveAndFlush(new Resource(
                name,
                category,
                "Test resource",
                status
        ));
        createdResourceIds.add(resource.getId());
        return resource;
    }
}
