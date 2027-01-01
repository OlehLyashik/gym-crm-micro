package com.epam.gym.workload;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.Date;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "eureka.client.enabled=false")
@AutoConfigureMockMvc
class WorkloadIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Value("${security.jwt.secret}")
    private String secret;

    private String bearer(String subject, String role) {
        return "Bearer " + Jwts.builder()
                .subject(subject)
                .claim("role", role)
                .expiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(Keys.hmacShaKeyFor(Decoders.BASE64.decode(secret)))
                .compact();
    }

    private ResultActions send(String token, String username, int minutes, String action) throws Exception {
        String body = """
                {"trainerUsername":"%s","trainerFirstName":"John","trainerLastName":"Doe","isActive":true,
                 "trainingDate":"2026-12-10","trainingDuration":%d,"actionType":"%s"}
                """.formatted(username, minutes, action);
        return mockMvc.perform(post("/api/v1/workloads")
                .header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private ResultActions month(String token, String username) throws Exception {
        return mockMvc.perform(get("/api/v1/workloads/{u}/years/2026/months/12", username)
                .header(HttpHeaders.AUTHORIZATION, token));
    }

    @Test
    void shouldSumAndSubtractMonthlyDuration() throws Exception {
        String service = bearer("gym-crm", "ROLE_SERVICE");
        send(service, "John.Doe", 60, "ADD").andExpect(status().isOk());
        send(service, "John.Doe", 30, "ADD").andExpect(status().isOk());
        month(service, "John.Doe").andExpect(jsonPath("$.trainingSummaryDuration").value(90));

        send(service, "John.Doe", 200, "DELETE").andExpect(status().isOk());
        month(service, "John.Doe").andExpect(jsonPath("$.trainingSummaryDuration").value(0));

        mockMvc.perform(get("/api/v1/workloads/John.Doe").header(HttpHeaders.AUTHORIZATION, service))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.years[0].year").value(2026))
                .andExpect(jsonPath("$.years[0].months[0].month").value(12));
    }

    @Test
    void shouldEnforceAccessRules() throws Exception {
        String service = bearer("gym-crm", "ROLE_SERVICE");
        String trainer = bearer("Jane.Roe", "ROLE_TRAINER");
        send(service, "Jane.Roe", 45, "ADD").andExpect(status().isOk());

        month(trainer, "Jane.Roe").andExpect(status().isOk());
        month(trainer, "Other.Person").andExpect(status().isForbidden());
        send(trainer, "Jane.Roe", 45, "ADD").andExpect(status().isForbidden());
        month("Bearer garbage", "Jane.Roe").andExpect(status().isUnauthorized());
        month(service, "No.Body").andExpect(status().isNotFound());
        send(service, "Jane.Roe", -1, "ADD").andExpect(status().isBadRequest());
        send(service, "Jane.Roe", 1, "UPDATE").andExpect(status().isBadRequest());
    }

    @Test
    void shouldRejectInvalidMonth() throws Exception {
        mockMvc.perform(get("/api/v1/workloads/John.Doe/years/2026/months/13")
                        .header(HttpHeaders.AUTHORIZATION, bearer("gym-crm", "ROLE_SERVICE")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void shouldPublishSwaggerContract() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/v1/workloads']").exists());
    }

    @Test
    void deleteForUnknownTrainerShouldBeIgnored() throws Exception {
        String service = bearer("gym-crm", "ROLE_SERVICE");
        send(service, "Ghost.User", 10, "DELETE").andExpect(status().isOk());
        month(service, "Ghost.User").andExpect(status().isNotFound());
    }
}
