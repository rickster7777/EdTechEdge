package com.edtech.userservice.integration;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.edtech.userservice.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class UserControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @BeforeEach
    void cleanUp() {
        userRepository.deleteAll();
    }

    @Test
    void shouldCreateUserAndReadItBack() throws Exception {
        String payload = "{\"email\":\" Student@Example.com \",\"fullName\":\"Test Student\","
                + "\"phoneNumber\":\"12345\",\"userType\":\"STUDENT\","
                + "\"profileImage\":\"https://example.com/student.png\"}";

        String response = mockMvc.perform(post("/api/v1/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value("student@example.com"))
                .andExpect(jsonPath("$.userType").value("STUDENT"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.profileImage").value("https://example.com/student.png"))
                .andExpect(jsonPath("$.createdAt").isNotEmpty())
                .andExpect(jsonPath("$.updatedAt").isNotEmpty())
                .andReturn().getResponse().getContentAsString();

        var persistedUser = userRepository.findByEmail("student@example.com").orElseThrow();
        org.junit.jupiter.api.Assertions.assertEquals("student@example.com", persistedUser.getEmail());

        UUID userId = UUID.fromString(objectMapper.readTree(response).get("id").asText());
        mockMvc.perform(get("/api/v1/users/{userId}", userId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("student@example.com"));
    }

    @Test
    void shouldRejectDuplicateEmailIgnoringCaseAndWhitespace() throws Exception {
        String payload = "{\"email\":\"teacher@example.com\",\"fullName\":\"Test Teacher\","
                + "\"userType\":\"TEACHER\"}";

        mockMvc.perform(post("/api/v1/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\" Teacher@Example.com \","
                                + "\"fullName\":\"Another Teacher\",\"userType\":\"TEACHER\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void shouldAllowUpdatingUserProfile() throws Exception {
        String createPayload = "{\"email\":\"teacher@example.com\",\"fullName\":\"Test Teacher\","
                + "\"userType\":\"TEACHER\"}";
        String created = mockMvc.perform(post("/api/v1/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createPayload))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        UUID id = UUID.fromString(objectMapper.readTree(created).get("id").asText());
        String updatePayload = "{\"fullName\":\"Updated Teacher\","
                + "\"profileImage\":\"https://example.com/teacher.png\"}";

        mockMvc.perform(put("/api/v1/users/{userId}", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updatePayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Updated Teacher"))
                .andExpect(jsonPath("$.profileImage").value("https://example.com/teacher.png"))
                .andExpect(jsonPath("$.userType").value("TEACHER"));
    }

    @Test
    void shouldRejectCreationOfPrivilegedRoles() throws Exception {
        mockMvc.perform(post("/api/v1/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"admin@example.com\",\"fullName\":\"Admin\","
                                + "\"userType\":\"PLATFORM_ADMIN\"}"))
                .andExpect(status().isBadRequest());
    }
}
