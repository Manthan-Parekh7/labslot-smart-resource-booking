package com.labslot.backend.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.labslot.backend.config.JwtProperties;
import com.labslot.backend.user.User;
import com.labslot.backend.user.UserRepository;
import com.labslot.backend.user.UserRole;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@Import(AuthIntegrationTest.ProtectedProbeConfig.class)
@Transactional
class AuthIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtDecoder jwtDecoder;

    @Autowired
    private JwtEncoder jwtEncoder;

    @Autowired
    private JwtProperties jwtProperties;

    @Test
    void registersStudentWithBcryptHashAndIgnoresPrivilegedRoleField() throws Exception {
        String body = """
                {
                  "name": "Alice Student",
                  "email": "Alice.Auth@Example.Edu",
                  "password": "StrongPassword123",
                  "role": "ADMIN"
                }
                """;

        MvcResult result = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.name").value("Alice Student"))
                .andExpect(jsonPath("$.email").value("alice.auth@example.edu"))
                .andExpect(jsonPath("$.role").value("STUDENT"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andExpect(jsonPath("$.password").doesNotExist())
                .andReturn();

        assertThat(result.getRequest().getSession(false)).isNull();

        User persisted = userRepository.findByEmailIgnoreCase("alice.auth@example.edu").orElseThrow();
        assertThat(persisted.getRole()).isEqualTo(UserRole.STUDENT);
        assertThat(persisted.getPasswordHash()).isNotEqualTo("StrongPassword123");
        assertThat(passwordEncoder.matches("StrongPassword123", persisted.getPasswordHash())).isTrue();
    }

    @Test
    void rejectsCaseInsensitiveDuplicateEmailAndInvalidRegistration() throws Exception {
        registerUser("Bob First", "dup.user@example.edu", "ValidPassword123");

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Bob Second",
                                  "email": "DUP.USER@EXAMPLE.EDU",
                                  "password": "AnotherPassword123"
                                }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "",
                                  "email": "not-an-email",
                                  "password": "short"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors.name").exists())
                .andExpect(jsonPath("$.fieldErrors.email").exists())
                .andExpect(jsonPath("$.fieldErrors.password").exists());
    }

    @Test
    void logsInAndIssuesVerifiableJwtWithDatabaseUserIdAsSubject() throws Exception {
        long userId = registerUser("Carol Login", "carol.login@example.edu", "CarolPass12345");

        MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "CAROL.LOGIN@EXAMPLE.EDU",
                                  "password": "CarolPass12345"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresInSeconds").value(jwtProperties.expiration().toSeconds()))
                .andExpect(jsonPath("$.user.id").value(userId))
                .andExpect(jsonPath("$.user.passwordHash").doesNotExist())
                .andReturn();

        assertThat(loginResult.getRequest().getSession(false)).isNull();

        JsonNode json = objectMapper.readTree(loginResult.getResponse().getContentAsString());
        String token = json.get("accessToken").stringValue();

        Jwt decoded = jwtDecoder.decode(token);
        assertThat(decoded.getSubject()).isEqualTo(String.valueOf(userId));
        assertThat(decoded.getClaimAsString("role")).isEqualTo("STUDENT");
        assertThat(decoded.getClaimAsString("iss")).isEqualTo(jwtProperties.issuer());
        assertThat(decoded.getIssuedAt()).isNotNull();
        assertThat(decoded.getExpiresAt()).isAfter(decoded.getIssuedAt());

        MvcResult probeResult = mockMvc.perform(get("/api/v1/test/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(userId))
                .andReturn();

        assertThat(probeResult.getRequest().getSession(false)).isNull();

        mockMvc.perform(get("/api/v1/test/admin")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    void rejectsWrongPasswordUnknownEmailAndDisabledUserWithEquivalentGenericError() throws Exception {
        registerUser("Dave User", "dave.auth@example.edu", "DavePass12345");
        long disabledId = registerUser("Disabled User", "disabled.auth@example.edu", "DisabledPass123");
        User disabled = userRepository.findById(disabledId).orElseThrow();
        disabled.setEnabled(false);
        userRepository.saveAndFlush(disabled);

        MvcResult wrongPassword = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "dave.auth@example.edu",
                                  "password": "WrongPassword999"
                                }
                                """))
                .andExpect(status().isUnauthorized())
                .andReturn();

        MvcResult unknownEmail = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "nobody@example.edu",
                                  "password": "WrongPassword999"
                                }
                                """))
                .andExpect(status().isUnauthorized())
                .andReturn();

        MvcResult disabledLogin = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "disabled.auth@example.edu",
                                  "password": "DisabledPass123"
                                }
                                """))
                .andExpect(status().isUnauthorized())
                .andReturn();

        String wrongPasswordMsg = objectMapper.readTree(wrongPassword.getResponse().getContentAsString()).get("message").stringValue();
        String unknownEmailMsg = objectMapper.readTree(unknownEmail.getResponse().getContentAsString()).get("message").stringValue();
        String disabledMsg = objectMapper.readTree(disabledLogin.getResponse().getContentAsString()).get("message").stringValue();

        assertThat(wrongPasswordMsg).isEqualTo("Invalid email or password");
        assertThat(unknownEmailMsg).isEqualTo(wrongPasswordMsg);
        assertThat(disabledMsg).isEqualTo(wrongPasswordMsg);
    }

    @Test
    void rejectsMissingMalformedExpiredAndInvalidSignatureTokens() throws Exception {
        mockMvc.perform(get("/api/v1/test/me"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/test/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer not-a-jwt"))
                .andExpect(status().isUnauthorized());

        Instant past = Instant.now().minusSeconds(3600);
        String expiredToken = jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(),
                JwtClaimsSet.builder()
                        .issuer(jwtProperties.issuer())
                        .subject("1")
                        .issuedAt(past.minusSeconds(600))
                        .expiresAt(past)
                        .claim("role", "STUDENT")
                        .build()
        )).getTokenValue();

        mockMvc.perform(get("/api/v1/test/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + expiredToken))
                .andExpect(status().isUnauthorized());

        SecretKeySpec otherKey = new SecretKeySpec(
                "different-signing-key-at-least-32-bytes!".getBytes(StandardCharsets.UTF_8),
                "HmacSHA256"
        );
        JwtEncoder wrongKeyEncoder = new NimbusJwtEncoder(new ImmutableSecret<>(otherKey));
        String wrongSigToken = wrongKeyEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(),
                JwtClaimsSet.builder()
                        .issuer(jwtProperties.issuer())
                        .subject("1")
                        .issuedAt(Instant.now())
                        .expiresAt(Instant.now().plusSeconds(600))
                        .claim("role", "STUDENT")
                        .build()
        )).getTokenValue();

        mockMvc.perform(get("/api/v1/test/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + wrongSigToken))
                .andExpect(status().isUnauthorized());

        String wrongIssuerToken = jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(),
                JwtClaimsSet.builder()
                        .issuer("wrong-issuer")
                        .subject("1")
                        .issuedAt(Instant.now())
                        .expiresAt(Instant.now().plusSeconds(600))
                        .claim("role", "STUDENT")
                        .build()
        )).getTokenValue();

        mockMvc.perform(get("/api/v1/test/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + wrongIssuerToken))
                .andExpect(status().isUnauthorized());

        Instant future = Instant.now().plusSeconds(600);
        String notBeforeFutureToken = jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(),
                JwtClaimsSet.builder()
                        .issuer(jwtProperties.issuer())
                        .subject("1")
                        .issuedAt(Instant.now())
                        .notBefore(future)
                        .expiresAt(future.plusSeconds(600))
                        .claim("role", "STUDENT")
                        .build()
        )).getTokenValue();

        mockMvc.perform(get("/api/v1/test/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + notBeforeFutureToken))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void enforces72Utf8BytePasswordLimitOnRegisterAndLogin() throws Exception {
        // 36 two-byte 'é' characters = 72 UTF-8 bytes (valid)
        String exactLimitPassword = "é".repeat(36);
        // 37 two-byte 'é' characters = 74 UTF-8 bytes (<= 72 chars, > 72 bytes: invalid)
        String overByteLimitPassword = "é".repeat(37);

        registerUser("Utf8 Valid", "utf8.valid@example.edu", exactLimitPassword);

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.createObjectNode()
                                .put("email", "utf8.valid@example.edu")
                                .put("password", exactLimitPassword)
                                .toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isString());

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.createObjectNode()
                                .put("name", "Utf8 TooLong")
                                .put("email", "utf8.long@example.edu")
                                .put("password", overByteLimitPassword)
                                .toString()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors.password").exists());

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.createObjectNode()
                                .put("email", "utf8.valid@example.edu")
                                .put("password", overByteLimitPassword)
                                .toString()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors.password").exists());
    }

    @Test
    void returnsUnauthorizedForInvalidJwtSubjects() throws Exception {
        String[] invalidSubjects = {null, " ", "abc", "0", "-5", "99999999999999999999999"};

        for (String subject : invalidSubjects) {
            JwtClaimsSet.Builder claimsBuilder = JwtClaimsSet.builder()
                    .issuer(jwtProperties.issuer())
                    .issuedAt(Instant.now())
                    .expiresAt(Instant.now().plusSeconds(600))
                    .claim("role", "STUDENT");
            if (subject != null) {
                claimsBuilder.subject(subject);
            }

            String token = jwtEncoder.encode(JwtEncoderParameters.from(
                    JwsHeader.with(MacAlgorithm.HS256).build(),
                    claimsBuilder.build()
            )).getTokenValue();

            mockMvc.perform(get("/api/v1/test/me")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.status").value(401))
                    .andExpect(jsonPath("$.message").value("Authentication required"));
        }
    }

    private long registerUser(String name, String email, String password) throws Exception {
        String payload = objectMapper.createObjectNode()
                .put("name", name)
                .put("email", email)
                .put("password", password)
                .toString();

        MvcResult result = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andReturn();

        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").longValue();
    }

    @TestConfiguration
    static class ProtectedProbeConfig {

        @RestController
        @RequestMapping("/api/v1/test")
        static class ProbeController {

            @GetMapping("/me")
            public ProbeResponse me(@AuthenticationPrincipal Jwt jwt) {
                return new ProbeResponse(AuthenticatedUserIdResolver.requireUserId(jwt));
            }

            @GetMapping("/admin")
            @PreAuthorize("hasRole('ADMIN')")
            public ProbeResponse admin(@AuthenticationPrincipal Jwt jwt) {
                return new ProbeResponse(AuthenticatedUserIdResolver.requireUserId(jwt));
            }
        }

        record ProbeResponse(Long userId) {
        }
    }
}
