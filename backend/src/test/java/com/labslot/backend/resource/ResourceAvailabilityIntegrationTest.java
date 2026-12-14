package com.labslot.backend.resource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.labslot.backend.auth.JwtTokenService;
import com.labslot.backend.booking.Booking;
import com.labslot.backend.booking.BookingRepository;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class ResourceAvailabilityIntegrationTest {

    private static final Instant T09 = Instant.parse("2027-05-10T09:00:00Z");
    private static final Instant T10 = Instant.parse("2027-05-10T10:00:00Z");
    private static final Instant T10_30 = Instant.parse("2027-05-10T10:30:00Z");
    private static final Instant T11 = Instant.parse("2027-05-10T11:00:00Z");
    private static final Instant T11_30 = Instant.parse("2027-05-10T11:30:00Z");
    private static final Instant T12 = Instant.parse("2027-05-10T12:00:00Z");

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
    void calculatesAvailabilityForOverlapAdjacentCancelledAndSeparateResources() throws Exception {
        User owner = createUser("avail-owner", UserRole.STUDENT);
        User viewer = createUser("avail-viewer", UserRole.FACULTY);
        Resource resourceA = createResource("Avail Lab A", ResourceStatus.ACTIVE);
        Resource resourceB = createResource("Avail Lab B", ResourceStatus.ACTIVE);

        // No bookings -> available=true
        mockMvc.perform(get("/api/v1/resources/{id}/availability", resourceA.getId())
                        .param("startTime", T10.toString())
                        .param("endTime", T11.toString())
                        .header(HttpHeaders.AUTHORIZATION, bearer(viewer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resourceId").value(resourceA.getId()))
                .andExpect(jsonPath("$.startTime").value(T10.toString()))
                .andExpect(jsonPath("$.endTime").value(T11.toString()))
                .andExpect(jsonPath("$.available").value(true))
                .andExpect(jsonPath("$.reason").doesNotExist());

        // Confirmed booking 10:30-11:30 on resourceA
        createConfirmedBooking(owner, resourceA, T10_30, T11_30);

        // Overlapping 10:00-11:00 -> available=false, reason=TIME_SLOT_UNAVAILABLE, no user/booking details leaked
        MvcResult unavailableResult = mockMvc.perform(get("/api/v1/resources/{id}/availability", resourceA.getId())
                        .param("startTime", T10.toString())
                        .param("endTime", T11.toString())
                        .header(HttpHeaders.AUTHORIZATION, bearer(viewer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resourceId").value(resourceA.getId()))
                .andExpect(jsonPath("$.available").value(false))
                .andExpect(jsonPath("$.reason").value("TIME_SLOT_UNAVAILABLE"))
                .andReturn();

        JsonNode unavailableJson = objectMapper.readTree(unavailableResult.getResponse().getContentAsString());
        assertThat(unavailableJson.propertyNames())
                .containsExactlyInAnyOrder("resourceId", "startTime", "endTime", "available", "reason");

        // Different resourceB for same interval -> available=true
        mockMvc.perform(get("/api/v1/resources/{id}/availability", resourceB.getId())
                        .param("startTime", T10.toString())
                        .param("endTime", T11.toString())
                        .header(HttpHeaders.AUTHORIZATION, bearer(viewer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(true));

        // Adjacent intervals on resourceA: 09:00-10:30 and 11:30-12:00 -> available=true
        mockMvc.perform(get("/api/v1/resources/{id}/availability", resourceA.getId())
                        .param("startTime", T09.toString())
                        .param("endTime", T10_30.toString())
                        .header(HttpHeaders.AUTHORIZATION, bearer(viewer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(true));

        mockMvc.perform(get("/api/v1/resources/{id}/availability", resourceA.getId())
                        .param("startTime", T11_30.toString())
                        .param("endTime", T12.toString())
                        .header(HttpHeaders.AUTHORIZATION, bearer(viewer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(true));

        // Cancelled booking 10:00-11:00 on resourceB does not block availability
        createCancelledBooking(owner, resourceB, T10, T11);
        mockMvc.perform(get("/api/v1/resources/{id}/availability", resourceB.getId())
                        .param("startTime", T10.toString())
                        .param("endTime", T11.toString())
                        .header(HttpHeaders.AUTHORIZATION, bearer(viewer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(true));
    }

    @Test
    void enforcesResourceStatusVisibilityForNonAdminsAndAdmins() throws Exception {
        User student = createUser("avail-vis-student", UserRole.STUDENT);
        User faculty = createUser("avail-vis-faculty", UserRole.FACULTY);
        User admin = createUser("avail-vis-admin", UserRole.ADMIN);

        Resource active = createResource("Avail Status Active", ResourceStatus.ACTIVE);
        Resource maintenance = createResource("Avail Status Maint", ResourceStatus.MAINTENANCE);
        Resource inactive = createResource("Avail Status Inactive", ResourceStatus.INACTIVE);

        // Non-admins receive 404 for MAINTENANCE and INACTIVE
        mockMvc.perform(get("/api/v1/resources/{id}/availability", maintenance.getId())
                        .param("startTime", T10.toString())
                        .param("endTime", T11.toString())
                        .header(HttpHeaders.AUTHORIZATION, bearer(student)))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/v1/resources/{id}/availability", inactive.getId())
                        .param("startTime", T10.toString())
                        .param("endTime", T11.toString())
                        .header(HttpHeaders.AUTHORIZATION, bearer(faculty)))
                .andExpect(status().isNotFound());

        // Admin sees ACTIVE as available, MAINTENANCE and INACTIVE as unavailable with status reason
        mockMvc.perform(get("/api/v1/resources/{id}/availability", active.getId())
                        .param("startTime", T10.toString())
                        .param("endTime", T11.toString())
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(true))
                .andExpect(jsonPath("$.reason").doesNotExist());

        mockMvc.perform(get("/api/v1/resources/{id}/availability", maintenance.getId())
                        .param("startTime", T10.toString())
                        .param("endTime", T11.toString())
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(false))
                .andExpect(jsonPath("$.reason").value("RESOURCE_MAINTENANCE"));

        mockMvc.perform(get("/api/v1/resources/{id}/availability", inactive.getId())
                        .param("startTime", T10.toString())
                        .param("endTime", T11.toString())
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(false))
                .andExpect(jsonPath("$.reason").value("RESOURCE_INACTIVE"));
    }

    @Test
    void validatesParametersAndRequiresAuthentication() throws Exception {
        User student = createUser("avail-val-student", UserRole.STUDENT);
        Resource resource = createResource("Avail Validation Lab", ResourceStatus.ACTIVE);

        // Unauthenticated -> 401
        mockMvc.perform(get("/api/v1/resources/{id}/availability", resource.getId())
                        .param("startTime", T10.toString())
                        .param("endTime", T11.toString()))
                .andExpect(status().isUnauthorized());

        // Missing startTime -> 400
        mockMvc.perform(get("/api/v1/resources/{id}/availability", resource.getId())
                        .param("endTime", T11.toString())
                        .header(HttpHeaders.AUTHORIZATION, bearer(student)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        // Missing endTime -> 400
        mockMvc.perform(get("/api/v1/resources/{id}/availability", resource.getId())
                        .param("startTime", T10.toString())
                        .header(HttpHeaders.AUTHORIZATION, bearer(student)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        // Malformed timestamp -> 400
        mockMvc.perform(get("/api/v1/resources/{id}/availability", resource.getId())
                        .param("startTime", "not-a-timestamp")
                        .param("endTime", T11.toString())
                        .header(HttpHeaders.AUTHORIZATION, bearer(student)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        // startTime == endTime -> 400
        mockMvc.perform(get("/api/v1/resources/{id}/availability", resource.getId())
                        .param("startTime", T10.toString())
                        .param("endTime", T10.toString())
                        .header(HttpHeaders.AUTHORIZATION, bearer(student)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        // startTime > endTime -> 400
        mockMvc.perform(get("/api/v1/resources/{id}/availability", resource.getId())
                        .param("startTime", T11.toString())
                        .param("endTime", T10.toString())
                        .header(HttpHeaders.AUTHORIZATION, bearer(student)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        // Invalid resource IDs -> 400
        mockMvc.perform(get("/api/v1/resources/{id}/availability", 0)
                        .param("startTime", T10.toString())
                        .param("endTime", T11.toString())
                        .header(HttpHeaders.AUTHORIZATION, bearer(student)))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/v1/resources/{id}/availability", "abc")
                        .param("startTime", T10.toString())
                        .param("endTime", T11.toString())
                        .header(HttpHeaders.AUTHORIZATION, bearer(student)))
                .andExpect(status().isBadRequest());

        // Missing resource -> 404
        mockMvc.perform(get("/api/v1/resources/{id}/availability", 999_999L)
                        .param("startTime", T10.toString())
                        .param("endTime", T11.toString())
                        .header(HttpHeaders.AUTHORIZATION, bearer(student)))
                .andExpect(status().isNotFound());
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

    private Resource createResource(String name, ResourceStatus status) {
        Resource resource = resourceRepository.saveAndFlush(new Resource(
                name,
                ResourceCategory.LAB,
                "Test resource",
                status
        ));
        createdResourceIds.add(resource.getId());
        return resource;
    }

    private Booking createConfirmedBooking(User user, Resource resource, Instant start, Instant end) {
        Booking booking = bookingRepository.saveAndFlush(new Booking(user, resource, start, end));
        createdBookingIds.add(booking.getId());
        return booking;
    }

    private Booking createCancelledBooking(User user, Resource resource, Instant start, Instant end) {
        Booking booking = new Booking(user, resource, start, end);
        booking.cancel(T09);
        Booking saved = bookingRepository.saveAndFlush(booking);
        createdBookingIds.add(saved.getId());
        return saved;
    }
}
