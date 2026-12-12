package com.labslot.backend.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.labslot.backend.auth.JwtTokenService;
import com.labslot.backend.resource.Resource;
import com.labslot.backend.resource.ResourceCategory;
import com.labslot.backend.resource.ResourceRepository;
import com.labslot.backend.resource.ResourceStatus;
import com.labslot.backend.user.User;
import com.labslot.backend.user.UserRepository;
import com.labslot.backend.user.UserRole;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class BookingReadAndCancelIntegrationTest {

    private static final Instant START = Instant.parse("2027-02-10T09:00:00Z");
    private static final Instant END = Instant.parse("2027-02-10T11:00:00Z");
    private static final Instant BEFORE_START = Instant.parse("2027-02-10T08:59:00Z");
    private static final Instant AFTER_START = Instant.parse("2027-02-10T09:01:00Z");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtTokenService jwtTokenService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ResourceRepository resourceRepository;

    @Autowired
    private BookingRepository bookingRepository;

    @MockitoBean
    private Clock clock;

    private final List<Long> createdBookingIds = new ArrayList<>();
    private final List<Long> createdResourceIds = new ArrayList<>();
    private final List<Long> createdUserIds = new ArrayList<>();

    @BeforeEach
    void setDefaultClock() {
        when(clock.instant()).thenReturn(BEFORE_START);
    }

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
    void listsBookingsScopedByRoleWithPaginationAndRejectsInvalidPagination() throws Exception {
        User student = createUser("student-list@example.edu", UserRole.STUDENT);
        User faculty = createUser("faculty-list@example.edu", UserRole.FACULTY);
        User admin = createUser("admin-list@example.edu", UserRole.ADMIN);

        Resource res1 = createResource("List Lab 1");
        Resource res2 = createResource("List Lab 2");
        Resource res3 = createResource("List Lab 3");

        Booking s1 = createBooking(student, res1, START, END);
        Booking s2 = createBooking(student, res2, START.plusSeconds(7200), END.plusSeconds(7200));
        Booking f1 = createBooking(faculty, res3, START, END);

        // Student sees only own bookings
        mockMvc.perform(get("/api/v1/bookings/me")
                        .param("page", "0")
                        .param("size", "1")
                        .header(HttpHeaders.AUTHORIZATION, bearer(student)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(1))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].userId").value(student.getId()));

        // Faculty sees only own booking
        mockMvc.perform(get("/api/v1/bookings/me")
                        .header(HttpHeaders.AUTHORIZATION, bearer(faculty)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].bookingId").value(f1.getId()))
                .andExpect(jsonPath("$.content[0].resourceName").value("List Lab 3"));

        // Non-admin forbidden from GET /api/v1/bookings
        mockMvc.perform(get("/api/v1/bookings")
                        .header(HttpHeaders.AUTHORIZATION, bearer(student)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        mockMvc.perform(get("/api/v1/bookings")
                        .header(HttpHeaders.AUTHORIZATION, bearer(faculty)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        // Admin sees bookings across users
        mockMvc.perform(get("/api/v1/bookings")
                        .param("page", "0")
                        .param("size", "20")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").isNumber())
                .andExpect(jsonPath("$.content[?(@.bookingId == %d)]".formatted(s1.getId())).exists())
                .andExpect(jsonPath("$.content[?(@.bookingId == %d)]".formatted(s2.getId())).exists())
                .andExpect(jsonPath("$.content[?(@.bookingId == %d)]".formatted(f1.getId())).exists());

        // Invalid pagination & sort parameters -> 400
        mockMvc.perform(get("/api/v1/bookings/me")
                        .param("page", "-1")
                        .header(HttpHeaders.AUTHORIZATION, bearer(student)))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/v1/bookings/me")
                        .param("size", "101")
                        .header(HttpHeaders.AUTHORIZATION, bearer(student)))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/v1/bookings/me")
                        .param("size", "0")
                        .header(HttpHeaders.AUTHORIZATION, bearer(student)))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/v1/bookings/me")
                        .param("sort", "user.passwordHash,asc")
                        .header(HttpHeaders.AUTHORIZATION, bearer(student)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void enforcesOwnershipAndAdminAccessOnBookingDetails() throws Exception {
        User owner = createUser("detail-owner@example.edu", UserRole.STUDENT);
        User other = createUser("detail-other@example.edu", UserRole.STUDENT);
        User admin = createUser("detail-admin@example.edu", UserRole.ADMIN);
        Resource resource = createResource("Detail Lab");
        Booking booking = createBooking(owner, resource, START, END);

        // Owner allowed
        mockMvc.perform(get("/api/v1/bookings/{id}", booking.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bookingId").value(booking.getId()))
                .andExpect(jsonPath("$.userId").value(owner.getId()))
                .andExpect(jsonPath("$.resourceId").value(resource.getId()))
                .andExpect(jsonPath("$.resourceName").value("Detail Lab"))
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.cancelledAt").doesNotExist());

        // Admin allowed
        mockMvc.perform(get("/api/v1/bookings/{id}", booking.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bookingId").value(booking.getId()));

        // Other non-admin forbidden
        mockMvc.perform(get("/api/v1/bookings/{id}", booking.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(other)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        // Nonexistent booking -> 404
        mockMvc.perform(get("/api/v1/bookings/{id}", 999_999L)
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));

        // Invalid path ID -> 400
        mockMvc.perform(get("/api/v1/bookings/{id}", "not-a-number")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void allowsOwnerAndAdminCancellationAndForbidsOtherUsers() throws Exception {
        User owner1 = createUser("cancel-owner1@example.edu", UserRole.STUDENT);
        User owner2 = createUser("cancel-owner2@example.edu", UserRole.FACULTY);
        User other = createUser("cancel-other@example.edu", UserRole.STUDENT);
        User admin = createUser("cancel-admin@example.edu", UserRole.ADMIN);

        Resource res1 = createResource("Cancel Lab 1");
        Resource res2 = createResource("Cancel Lab 2");
        Booking b1 = createBooking(owner1, res1, START, END);
        Booking b2 = createBooking(owner2, res2, START, END);

        // Other non-admin cannot cancel
        mockMvc.perform(patch("/api/v1/bookings/{id}/cancel", b1.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(other)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        // Owner cancels before start time
        when(clock.instant()).thenReturn(BEFORE_START);
        mockMvc.perform(patch("/api/v1/bookings/{id}/cancel", b1.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bookingId").value(b1.getId()))
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.cancelledAt").value(BEFORE_START.toString()))
                .andExpect(jsonPath("$.startTime").value(START.toString()))
                .andExpect(jsonPath("$.endTime").value(END.toString()))
                .andExpect(jsonPath("$.resourceId").value(res1.getId()))
                .andExpect(jsonPath("$.userId").value(owner1.getId()));

        Booking reloaded = bookingRepository.findById(b1.getId()).orElseThrow();
        assertThat(reloaded.getStatus()).isEqualTo(BookingStatus.CANCELLED);
        assertThat(reloaded.getCancelledAt()).isEqualTo(BEFORE_START);
        assertThat(reloaded.getStartTime()).isEqualTo(START);
        assertThat(reloaded.getEndTime()).isEqualTo(END);
        assertThat(reloaded.getResource().getId()).isEqualTo(res1.getId());
        assertThat(reloaded.getUser().getId()).isEqualTo(owner1.getId());

        // Already cancelled -> 409
        mockMvc.perform(patch("/api/v1/bookings/{id}/cancel", b1.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner1)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));

        // Admin can cancel another user's future booking
        mockMvc.perform(patch("/api/v1/bookings/{id}/cancel", b2.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.cancelledAt").value(BEFORE_START.toString()));
    }

    @Test
    void rejectsCancellationAtExactStartTimeAndAfterStartTime() throws Exception {
        User owner = createUser("boundary-owner@example.edu", UserRole.STUDENT);
        Resource res = createResource("Boundary Lab");
        Booking booking = createBooking(owner, res, START, END);

        // Exact start instant -> 409
        when(clock.instant()).thenReturn(START);
        mockMvc.perform(patch("/api/v1/bookings/{id}/cancel", booking.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));

        // After start instant -> 409
        when(clock.instant()).thenReturn(AFTER_START);
        mockMvc.perform(patch("/api/v1/bookings/{id}/cancel", booking.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));

        Booking stillConfirmed = bookingRepository.findById(booking.getId()).orElseThrow();
        assertThat(stillConfirmed.getStatus()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(stillConfirmed.getCancelledAt()).isNull();
    }

    @Test
    void rejectsMissingAndInvalidJwtOnReadAndCancelEndpoints() throws Exception {
        mockMvc.perform(get("/api/v1/bookings/me"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/bookings")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer invalid"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/bookings/1"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(patch("/api/v1/bookings/1/cancel")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer invalid"))
                .andExpect(status().isUnauthorized());
    }

    private String bearer(User user) {
        return "Bearer " + jwtTokenService.issueToken(user).tokenValue();
    }

    private User createUser(String email, UserRole role) {
        User user = userRepository.saveAndFlush(new User(
                "Test User",
                email + "." + System.nanoTime(),
                "placeholder-password-hash",
                role
        ));
        createdUserIds.add(user.getId());
        return user;
    }

    private Resource createResource(String name) {
        Resource resource = resourceRepository.saveAndFlush(new Resource(
                name,
                ResourceCategory.LAB,
                "Test resource",
                ResourceStatus.ACTIVE
        ));
        createdResourceIds.add(resource.getId());
        return resource;
    }

    private Booking createBooking(User user, Resource resource, Instant start, Instant end) {
        Booking booking = bookingRepository.saveAndFlush(new Booking(user, resource, start, end));
        createdBookingIds.add(booking.getId());
        return booking;
    }
}
