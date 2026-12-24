package com.sakshambaranwal.userservice;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.client.RestTemplate;

import com.sakshambaranwal.userservice.config.JwtService;
import com.sakshambaranwal.userservice.entity.Role;
import com.sakshambaranwal.userservice.entity.User;
import com.sakshambaranwal.userservice.repository.UserRepository;
import com.sakshambaranwal.userservice.service.UserService;

@SpringBootTest
@AutoConfigureMockMvc
class SecurityFixesTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserService userService;

    @Autowired
    private JwtService jwtService;

    @Test
    void registerIgnoresAdminRoleAndPremiumFlags() throws Exception {
        String payload = """
                {
                  "username": "normal_reg_user",
                  "password": "password123",
                  "email": "normal_reg@example.com",
                  "phone": "09876543210",
                  "role": "ADMIN",
                  "premium": true
                }
                """;

        mockMvc.perform(post("/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated());

        User saved = userRepository.findByUsername("normal_reg_user").orElseThrow();
        assertEquals(Role.USER, saved.getRole());
        assertFalse(saved.getPremium());
        assertFalse(saved.isEmailVerified());
        assertFalse(saved.isPhoneVerified());
        assertEquals("9876543210", saved.getPhone());

        // Phone duplicate check without findAll() should block +91 variant
        String dupPayload = """
                {
                  "username": "dup_phone_user",
                  "password": "password123",
                  "phone": "+91 98765-43210"
                }
                """;
        mockMvc.perform(post("/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(dupPayload))
                .andExpect(status().isBadRequest())
                .andExpect(status().is4xxClientError());
    }

    @Test
    void lookupDoesNotExposeEmailOrPhone() throws Exception {
        String callerJwt = jwtService.generateToken("lookup_caller");
        User caller = new User();
        caller.setUsername("lookup_caller");
        caller.setPassword("encoded");
        caller.setRole(Role.USER);
        caller.setPremium(false);
        userRepository.save(caller);

        User target = new User();
        target.setUsername("lookup_target");
        target.setPassword("encoded");
        target.setEmail("secret@example.com");
        target.setPhone("9123456789");
        target.setUpiId("target@upi");
        target.setFirstname("Target");
        target.setRole(Role.USER);
        target.setPremium(false);
        userRepository.save(target);

        mockMvc.perform(get("/user/lookup")
                        .param("query", "lookup_target")
                        .header("Authorization", "Bearer " + callerJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.found").value(true))
                .andExpect(jsonPath("$.username").value("lookup_target"))
                .andExpect(jsonPath("$.upiId").value("target@upi"))
                .andExpect(jsonPath("$.email").doesNotExist())
                .andExpect(jsonPath("$.phone").doesNotExist())
                .andExpect(jsonPath("$.currency").doesNotExist());
    }

    @Test
    void corsRejectsDisallowedOrigin() throws Exception {
        mockMvc.perform(options("/ping")
                        .header("Origin", "https://evil.example.com")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(header().string("Access-Control-Allow-Origin", not(containsString("evil.example.com"))));
    }

    @Test
    void googleLoginRejectsWrongAudienceAndUnverifiedEmail() {
        RestTemplate original = (RestTemplate) ReflectionTestUtils.getField(userService, "restTemplate");
        RestTemplate mockRest = mock(RestTemplate.class);
        ReflectionTestUtils.setField(userService, "restTemplate", mockRest);
        try {
            when(mockRest.getForEntity(anyString(), eq(Map.class)))
                    .thenReturn(ResponseEntity.ok(Map.of(
                            "email", "victim@example.com",
                            "email_verified", "true",
                            "aud", "wrong-client-id"
                    )));

            assertThrows(IllegalArgumentException.class, () -> userService.loginWithGoogle("fake-token"));

            when(mockRest.getForEntity(anyString(), eq(Map.class)))
                    .thenReturn(ResponseEntity.ok(Map.of(
                            "email", "victim@example.com",
                            "email_verified", "false",
                            "aud", "test-google-client-id"
                    )));

            assertThrows(IllegalArgumentException.class, () -> userService.loginWithGoogle("fake-token"));
        } finally {
            ReflectionTestUtils.setField(userService, "restTemplate", original);
        }
    }
}
