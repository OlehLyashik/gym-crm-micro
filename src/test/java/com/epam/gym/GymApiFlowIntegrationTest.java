package com.epam.gym;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.List;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:gym_api_flow;DB_CLOSE_DELAY=-1;MODE=MySQL")
@AutoConfigureMockMvc
@ActiveProfiles("local")
class GymApiFlowIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void fullTraineeAndTrainerLifecycleWithJwtAndBruteForce() throws Exception {
        JsonNode trainee = register("/api/v1/trainees",
                Map.of("firstName", "Flow", "lastName", "Trainee", "address", "Kyiv"), 201);
        JsonNode trainer = register("/api/v1/trainers",
                Map.of("firstName", "Flow", "lastName", "Trainer", "specializationId", 1), 201);
        String tee = trainee.get("username").asText();
        String teePass = trainee.get("password").asText();
        String teeToken = trainee.get("token").asText();
        String tnr = trainer.get("username").asText();
        String tnrPass = trainer.get("password").asText();

        mockMvc.perform(auth(get("/api/v1/training-types"), teeToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(5));

        mockMvc.perform(auth(get("/api/v1/trainees/{u}/unassigned-trainers", tee), teeToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].username").value(tnr));
        mockMvc.perform(json(auth(put("/api/v1/trainees/{u}/trainers", tee), teeToken),
                        Map.of("traineeUsername", tee, "trainerUsernames", List.of(tnr))))
                .andExpect(status().isOk());
        mockMvc.perform(json(auth(put("/api/v1/trainees/{u}/trainers", tee), teeToken),
                        Map.of("traineeUsername", tee, "trainerUsernames", List.of("No.Body"))))
                .andExpect(status().isNotFound());

        mockMvc.perform(json(auth(post("/api/v1/trainings"), teeToken),
                        Map.of("traineeUsername", tee, "trainerUsername", tnr, "trainingName", "Cardio",
                                "trainingDate", "2026-12-14", "trainingDuration", 60)))
                .andExpect(status().isOk());

        // Trainer login
        String tnrLoginJson = mockMvc.perform(json(post("/api/v1/auth/login"),
                        Map.of("username", tnr, "password", tnrPass)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String tnrToken = objectMapper.readTree(tnrLoginJson).get("token").asText();

        mockMvc.perform(auth(get("/api/v1/trainees/{u}/trainings", tee), teeToken)
                        .param("periodFrom", "2026-12-01").param("periodTo", "2026-12-31")
                        .param("trainerName", "Flow").param("trainingType", "Fitness"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].trainingName").value("Cardio"));
        mockMvc.perform(auth(get("/api/v1/trainers/{u}/trainings", tnr), tnrToken)
                        .param("periodFrom", "2026-12-01").param("periodTo", "2026-12-31")
                        .param("traineeName", "Flow"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].trainingName").value("Cardio"));

        // Brute force check: 3 bad logins -> 423 Locked
        for (int i = 0; i < 3; i++) {
            mockMvc.perform(json(post("/api/v1/auth/login"),
                            Map.of("username", tee, "password", "wrongPass")))
                    .andExpect(status().isUnauthorized());
        }
        mockMvc.perform(json(post("/api/v1/auth/login"),
                        Map.of("username", tee, "password", teePass)))
                .andExpect(status().isLocked());

        // CORS preflight check
        mockMvc.perform(options("/api/v1/auth/login")
                        .header("Origin", "http://localhost:3000")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:3000"));
    }

    @Test
    void errorsShouldBeMappedToProperStatuses() throws Exception {
        JsonNode user = register("/api/v1/trainees",
                Map.of("firstName", "Error", "lastName", "Check"), 201);
        String username = user.get("username").asText();
        String password = user.get("password").asText();

        String loginJson = mockMvc.perform(json(post("/api/v1/auth/login"),
                        Map.of("username", username, "password", password)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String token = objectMapper.readTree(loginJson).get("token").asText();

        mockMvc.perform(auth(get("/no-such-page"), token)).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/training-types")).andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/v1/training-types")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/trainees").contentType(MediaType.TEXT_PLAIN).content("x"))
                .andExpect(status().isUnsupportedMediaType());
        mockMvc.perform(json(post("/api/v1/trainees"), Map.of("firstName", "", "lastName", "")))
                .andExpect(status().isBadRequest());
    }

    private JsonNode register(String url, Map<String, Object> body, int expectedStatus) throws Exception {
        String response = mockMvc.perform(json(post(url), body))
                .andExpect(status().isCreated())
                .andExpect(status().is(expectedStatus))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response);
    }

    private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, Object body) throws Exception {
        return request.contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(body));
    }

    private MockHttpServletRequestBuilder auth(MockHttpServletRequestBuilder request, String jwtToken) {
        return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtToken);
    }
}
