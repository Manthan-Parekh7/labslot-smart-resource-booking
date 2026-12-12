package com.labslot.backend.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
class BookingControllerIntegrationTest {

    private static final Instant START = Instant.parse("2027-01-10T09:00:00Z");
    private static final Instant END = Instant.parse("2027-01-10T11:00:00Z");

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

    @Autowired
    private IdempotencyRecordRepository idempotencyRecordRepository;

    private final List<Long> createdUserIds = new ArrayList<>();
    private final List<Long> createdResourceIds = new ArrayList<>();
    private final List<TrackedIdempotencyKey> trackedKeys = new ArrayList<>();

    @AfterEach
    void cleanup() {
        for (Long resourceId : createdResourceIds) {
            List<Booking> bookings = bookingRepository.findByResourceId(resourceId);
            if (!bookings.isEmpty()) {
                bookingRepository.deleteAllInBatch(bookings);
            }
        }
        for (TrackedIdempotencyKey entry : trackedKeys) {
            idempotencyRecordRepository
                    .findByUserIdAndIdempotencyKey(entry.userId(), entry.idempotencyKey())
                    .ifPresent(idempotencyRecordRepository::delete);
        }
        trackedKeys.clear();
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
    void rejectsMissingAndInvalidJwtWithUnauthorized() throws Exception {
        Resource resource = createResource("Auth Test Lab", ResourceStatus.ACTIVE);
        String body = bookingJson(resource.getId(), START.toString(), END.toString());

        mockMvc.perform(post("/api/v1/bookings")
                        .header("Idempotency-Key", "unauth-key-" + System.nanoTime())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        mockMvc.perform(post("/api/v1/bookings")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer invalid-token")
                        .header("Idempotency-Key", "invalid-jwt-key-" + System.nanoTime())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void createsBookingForAuthenticatedUserAndIgnoresClientSuppliedUserId() throws Exception {
        User authenticated = createUser("auth-owner@example.edu");
        User otherUser = createUser("spoofed-owner@example.edu");
        Resource resource = createResource("Create Test Lab", ResourceStatus.ACTIVE);
        String token = issueToken(authenticated);
        String key = trackKey(authenticated.getId(), "create-key-" + System.nanoTime());

        String bodyWithSpoofedUserId = objectMapper.createObjectNode()
                .put("resourceId", resource.getId())
                .put("startTime", START.toString())
                .put("endTime", END.toString())
                .put("userId", otherUser.getId())
                .toString();

        MvcResult result = mockMvc.perform(post("/api/v1/bookings")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bodyWithSpoofedUserId))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.bookingId").isNumber())
                .andExpect(jsonPath("$.resourceId").value(resource.getId()))
                .andExpect(jsonPath("$.startTime").value(START.toString()))
                .andExpect(jsonPath("$.endTime").value(END.toString()))
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andReturn();

        long bookingId = objectMapper.readTree(result.getResponse().getContentAsString())
                .get("bookingId").longValue();
        Booking persisted = bookingRepository.findById(bookingId).orElseThrow();
        assertThat(persisted.getUser().getId()).isEqualTo(authenticated.getId());
        assertThat(persisted.getUser().getId()).isNotEqualTo(otherUser.getId());
    }

    @Test
    void replaysOriginalResponseOnDuplicateKeyAndRejectsPayloadMismatch() throws Exception {
        User user = createUser("idem-owner@example.edu");
        Resource resource1 = createResource("Idem Lab 1", ResourceStatus.ACTIVE);
        Resource resource2 = createResource("Idem Lab 2", ResourceStatus.ACTIVE);
        String token = issueToken(user);
        String key = trackKey(user.getId(), "replay-key-" + System.nanoTime());
        String body = bookingJson(resource1.getId(), START.toString(), END.toString());

        MvcResult first = mockMvc.perform(post("/api/v1/bookings")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();

        MvcResult replay = mockMvc.perform(post("/api/v1/bookings")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode firstJson = objectMapper.readTree(first.getResponse().getContentAsString());
        JsonNode replayJson = objectMapper.readTree(replay.getResponse().getContentAsString());
        assertBookingSnapshotEquals(replayJson, firstJson);
        assertThat(bookingRepository.findByResourceId(resource1.getId())).hasSize(1);

        mockMvc.perform(post("/api/v1/bookings")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingJson(resource2.getId(), START.toString(), END.toString())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void scopesIdempotencyKeysPerAuthenticatedUser() throws Exception {
        User user1 = createUser("scope-user1@example.edu");
        User user2 = createUser("scope-user2@example.edu");
        Resource resource1 = createResource("Scope Lab 1", ResourceStatus.ACTIVE);
        Resource resource2 = createResource("Scope Lab 2", ResourceStatus.ACTIVE);
        String sharedKey = "shared-key-" + System.nanoTime();
        trackKey(user1.getId(), sharedKey);
        trackKey(user2.getId(), sharedKey);

        MvcResult first = mockMvc.perform(post("/api/v1/bookings")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + issueToken(user1))
                        .header("Idempotency-Key", sharedKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingJson(resource1.getId(), START.toString(), END.toString())))
                .andExpect(status().isCreated())
                .andReturn();

        MvcResult second = mockMvc.perform(post("/api/v1/bookings")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + issueToken(user2))
                        .header("Idempotency-Key", sharedKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingJson(resource2.getId(), START.toString(), END.toString())))
                .andExpect(status().isCreated())
                .andReturn();

        long booking1Id = objectMapper.readTree(first.getResponse().getContentAsString()).get("bookingId").longValue();
        long booking2Id = objectMapper.readTree(second.getResponse().getContentAsString()).get("bookingId").longValue();
        assertThat(booking2Id).isNotEqualTo(booking1Id);
    }

    @Test
    void rejectsInvalidHeadersAndRequestPayloadsWithBadRequest() throws Exception {
        User user = createUser("validation@example.edu");
        Resource resource = createResource("Validation Lab", ResourceStatus.ACTIVE);
        String token = issueToken(user);
        String validBody = bookingJson(resource.getId(), START.toString(), END.toString());

        // Missing Idempotency-Key header
        mockMvc.perform(post("/api/v1/bookings")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        // Blank Idempotency-Key header
        mockMvc.perform(post("/api/v1/bookings")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header("Idempotency-Key", "   ")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        // Oversized Idempotency-Key header (> 100 chars)
        mockMvc.perform(post("/api/v1/bookings")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header("Idempotency-Key", "k".repeat(101))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        // Missing resourceId
        mockMvc.perform(post("/api/v1/bookings")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header("Idempotency-Key", "valid-key-" + System.nanoTime())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "startTime": "2027-01-10T09:00:00Z",
                                  "endTime": "2027-01-10T11:00:00Z"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.resourceId").exists());

        // Malformed timestamp
        mockMvc.perform(post("/api/v1/bookings")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header("Idempotency-Key", "valid-key-" + System.nanoTime())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingJson(resource.getId(), "not-a-timestamp", END.toString())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        // Missing endTime
        mockMvc.perform(post("/api/v1/bookings")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header("Idempotency-Key", "valid-key-" + System.nanoTime())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "resourceId": %d,
                                  "startTime": "2027-01-10T09:00:00Z"
                                }
                                """.formatted(resource.getId())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.endTime").exists());

        // startTime >= endTime
        mockMvc.perform(post("/api/v1/bookings")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header("Idempotency-Key", "valid-key-" + System.nanoTime())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingJson(resource.getId(), END.toString(), START.toString())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void mapsMissingResourceInactiveResourceAndOverlapConflict() throws Exception {
        User user1 = createUser("domain-1@example.edu");
        User user2 = createUser("domain-2@example.edu");
        Resource active = createResource("Domain Active Lab", ResourceStatus.ACTIVE);
        Resource inactive = createResource("Domain Inactive Lab", ResourceStatus.INACTIVE);
        String token1 = issueToken(user1);
        String token2 = issueToken(user2);

        // Nonexistent resource -> 404
        mockMvc.perform(post("/api/v1/bookings")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token1)
                        .header("Idempotency-Key", "missing-res-" + System.nanoTime())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingJson(999_999L, START.toString(), END.toString())))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));

        // Inactive resource -> 409
        mockMvc.perform(post("/api/v1/bookings")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token1)
                        .header("Idempotency-Key", "inactive-res-" + System.nanoTime())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingJson(inactive.getId(), START.toString(), END.toString())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));

        // First booking succeeds -> 201
        String firstKey = trackKey(user1.getId(), "conflict-first-" + System.nanoTime());
        mockMvc.perform(post("/api/v1/bookings")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token1)
                        .header("Idempotency-Key", firstKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingJson(active.getId(), START.toString(), END.toString())))
                .andExpect(status().isCreated());

        // Overlapping booking -> 409
        mockMvc.perform(post("/api/v1/bookings")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token2)
                        .header("Idempotency-Key", "conflict-second-" + System.nanoTime())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingJson(active.getId(), START.plusSeconds(1800).toString(), END.plusSeconds(1800).toString())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    private String bookingJson(Long resourceId, String startTime, String endTime) {
        return objectMapper.createObjectNode()
                .put("resourceId", resourceId)
                .put("startTime", startTime)
                .put("endTime", endTime)
                .toString();
    }

    private void assertBookingSnapshotEquals(JsonNode actual, JsonNode expected) {
        assertThat(actual.size()).isEqualTo(5);
        assertThat(actual.get("bookingId").longValue()).isEqualTo(expected.get("bookingId").longValue());
        assertThat(actual.get("resourceId").longValue()).isEqualTo(expected.get("resourceId").longValue());
        assertThat(actual.get("startTime").stringValue()).isEqualTo(expected.get("startTime").stringValue());
        assertThat(actual.get("endTime").stringValue()).isEqualTo(expected.get("endTime").stringValue());
        assertThat(actual.get("status").stringValue()).isEqualTo(expected.get("status").stringValue());
    }

    private String issueToken(User user) {
        return jwtTokenService.issueToken(user).tokenValue();
    }

    private User createUser(String email) {
        User user = userRepository.saveAndFlush(new User(
                "API Test User",
                email + "." + System.nanoTime(),
                "placeholder-password-hash",
                UserRole.STUDENT
        ));
        createdUserIds.add(user.getId());
        return user;
    }

    private Resource createResource(String name, ResourceStatus status) {
        Resource resource = resourceRepository.saveAndFlush(new Resource(
                name,
                ResourceCategory.LAB,
                "API test resource",
                status
        ));
        createdResourceIds.add(resource.getId());
        return resource;
    }

    private String trackKey(Long userId, String key) {
        trackedKeys.add(new TrackedIdempotencyKey(userId, key));
        return key;
    }

    private record TrackedIdempotencyKey(Long userId, String idempotencyKey) {
    }
}
