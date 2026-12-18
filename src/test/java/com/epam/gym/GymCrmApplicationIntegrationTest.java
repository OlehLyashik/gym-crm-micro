package com.epam.gym;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.actuate.observability.AutoConfigureObservability;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureObservability
@ActiveProfiles("local")
class GymCrmApplicationIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void actuatorHealthAndPrometheusEndpointsShouldBeExposed() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components.gymDatabase.status").value("UP"))
                .andExpect(jsonPath("$.components.gymUsers.status").value("UP"));

        mockMvc.perform(get("/actuator/prometheus"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("gym_trainee_registrations_total")));
    }

    @Test
    void registeredTraineeShouldAuthenticateWithJwtLogoutAndRejectInvalidToken() throws Exception {
        String body = mockMvc.perform(post("/api/v1/trainees")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\":\"Flow\",\"lastName\":\"Check\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String username = JsonPath.read(body, "$.username");
        String password = JsonPath.read(body, "$.password");

        String loginResp = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String token = JsonPath.read(loginResp, "$.token");

        String base = "/api/v1/trainees/" + username;
        for (String url : new String[]{base, base + "/unassigned-trainers", base + "/trainings", "/api/v1/training-types"}) {
            mockMvc.perform(get(url).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                    .andExpect(status().isOk());
        }

        // Unauthenticated request should fail with 401
        mockMvc.perform(get(base)).andExpect(status().isUnauthorized());

        // Logout invalidates token
        mockMvc.perform(post("/api/v1/auth/logout").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk());
        mockMvc.perform(get(base).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }
}
