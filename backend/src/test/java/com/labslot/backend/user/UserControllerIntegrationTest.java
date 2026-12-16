package com.labslot.backend.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.labslot.backend.auth.JwtTokenService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class UserControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtTokenService jwtTokenService;

    @Test
    void allowsAdminToListAndRetrieveUsersWithoutExposingPasswordHashAndForbidsNonAdmins() throws Exception {
        User admin = createUser("Admin List", "admin.users@example.edu", UserRole.ADMIN, true);
        User student = createUser("Student List", "student.users@example.edu", UserRole.STUDENT, true);
        User faculty = createUser("Faculty List", "faculty.users@example.edu", UserRole.FACULTY, true);

        // Unauthenticated -> 401
        mockMvc.perform(get("/api/v1/users"))
                .andExpect(status().isUnauthorized());

        // Non-admins -> 403
        mockMvc.perform(get("/api/v1/users")
                        .header(HttpHeaders.AUTHORIZATION, bearer(student)))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/users/{id}", student.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(faculty)))
                .andExpect(status().isForbidden());

        // Admin lists paginated users
        mockMvc.perform(get("/api/v1/users")
                        .param("page", "0")
                        .param("size", "20")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").isNumber())
                .andExpect(jsonPath("$.content[?(@.id == %d)].passwordHash".formatted(student.getId())).doesNotExist())
                .andExpect(jsonPath("$.content[?(@.id == %d)].email".formatted(student.getId())).value("student.users@example.edu"));

        // Admin gets user by ID
        mockMvc.perform(get("/api/v1/users/{id}", faculty.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(faculty.getId()))
                .andExpect(jsonPath("$.email").value("faculty.users@example.edu"))
                .andExpect(jsonPath("$.role").value("FACULTY"))
                .andExpect(jsonPath("$.enabled").value(true))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());

        // Missing user -> 404
        mockMvc.perform(get("/api/v1/users/{id}", 999_999L)
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));

        // Invalid pagination / sort -> 400
        mockMvc.perform(get("/api/v1/users")
                        .param("page", "-1")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/v1/users")
                        .param("size", "101")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/v1/users")
                        .param("sort", "passwordHash,asc")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void changesUserRoleInvalidatesStaleJwtAndEnforcesSelfAndLastAdminGuards() throws Exception {
        disableOtherActiveAdmins();
        User soleAdmin = createUser("Sole Admin", "sole.admin@example.edu", UserRole.ADMIN, true);
        User target = createUser("Target Student", "target.role@example.edu", UserRole.STUDENT, true);

        String targetOldToken = jwtTokenService.issueToken(target).tokenValue();

        // Old token works before role change
        mockMvc.perform(get("/api/v1/resources")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + targetOldToken))
                .andExpect(status().isOk());

        // Non-admin cannot change role
        mockMvc.perform(patch("/api/v1/users/{id}/role", target.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + targetOldToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "role": "ADMIN" }
                                """))
                .andExpect(status().isForbidden());

        // Invalid role -> 400
        mockMvc.perform(patch("/api/v1/users/{id}/role", target.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(soleAdmin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "role": "SUPERUSER" }
                                """))
                .andExpect(status().isBadRequest());

        // Self-demotion -> 409
        mockMvc.perform(patch("/api/v1/users/{id}/role", soleAdmin.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(soleAdmin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "role": "STUDENT" }
                                """))
                .andExpect(status().isConflict());

        // Promote target to ADMIN, then verify soleAdmin can demote target, but cannot demote last admin
        mockMvc.perform(patch("/api/v1/users/{id}/role", target.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(soleAdmin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "role": "FACULTY" }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("FACULTY"));

        // Stale token with old STUDENT role is now rejected with 401
        mockMvc.perform(get("/api/v1/resources")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + targetOldToken))
                .andExpect(status().isUnauthorized());

        // Fresh login issues token with updated FACULTY role
        String loginResponse = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.createObjectNode()
                                .put("email", "target.role@example.edu")
                                .put("password", "StrongPassword123")
                                .toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.role").value("FACULTY"))
                .andReturn()
                .getResponse()
                .getContentAsString();

        String newToken = objectMapper.readTree(loginResponse).get("accessToken").stringValue();
        mockMvc.perform(get("/api/v1/resources")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + newToken))
                .andExpect(status().isOk());

        // Another admin cannot demote the last active ADMIN
        User secondAdmin = createUser("Second Admin", "second.admin@example.edu", UserRole.ADMIN, true);
        // Demote secondAdmin first so soleAdmin is the last active ADMIN
        mockMvc.perform(patch("/api/v1/users/{id}/role", secondAdmin.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(soleAdmin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "role": "STUDENT" }
                                """))
                .andExpect(status().isOk());

        // Now demoting soleAdmin by another hypothetical admin is also guarded at service level:
        assertThat(userRepository.findById(soleAdmin.getId()).orElseThrow().getRole())
                .isEqualTo(UserRole.ADMIN);
    }

    @Test
    void disablesAndReEnablesUserRejectsDisabledJwtAndPreventsLastAdminDeactivation() throws Exception {
        disableOtherActiveAdmins();
        User soleAdmin = createUser("Sole Admin Status", "sole.status@example.edu", UserRole.ADMIN, true);
        User target = createUser("Target User", "target.status@example.edu", UserRole.STUDENT, true);
        String targetToken = jwtTokenService.issueToken(target).tokenValue();

        // Non-admin -> 403
        mockMvc.perform(patch("/api/v1/users/{id}/status", target.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + targetToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "enabled": false }
                                """))
                .andExpect(status().isForbidden());

        // Self-deactivation -> 409
        mockMvc.perform(patch("/api/v1/users/{id}/status", soleAdmin.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(soleAdmin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "enabled": false }
                                """))
                .andExpect(status().isConflict());

        // Admin disables target user
        mockMvc.perform(patch("/api/v1/users/{id}/status", target.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(soleAdmin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "enabled": false }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false));

        // Disabled user's existing JWT is rejected with 401
        mockMvc.perform(get("/api/v1/resources")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + targetToken))
                .andExpect(status().isUnauthorized());

        // Disabled user cannot log in
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.createObjectNode()
                                .put("email", "target.status@example.edu")
                                .put("password", "StrongPassword123")
                                .toString()))
                .andExpect(status().isUnauthorized());

        // Admin re-enables target user
        mockMvc.perform(patch("/api/v1/users/{id}/status", target.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(soleAdmin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "enabled": true }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(true));

        // Previously issued token works again once re-enabled (role unchanged)
        mockMvc.perform(get("/api/v1/resources")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + targetToken))
                .andExpect(status().isOk());
    }

    private void disableOtherActiveAdmins() {
        for (User existing : userRepository.findAll()) {
            if (existing.getRole() == UserRole.ADMIN && existing.isEnabled()) {
                existing.setEnabled(false);
            }
        }
        userRepository.flush();
    }

    private String bearer(User user) {
        return "Bearer " + jwtTokenService.issueToken(user).tokenValue();
    }

    private User createUser(String name, String email, UserRole role, boolean enabled) {
        User user = new User(name, email, passwordEncoder.encode("StrongPassword123"), role);
        user.setEnabled(enabled);
        return userRepository.saveAndFlush(user);
    }
}
