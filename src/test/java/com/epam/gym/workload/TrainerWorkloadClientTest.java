package com.epam.gym.workload;

import com.epam.gym.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.cloud.client.DefaultServiceInstance;
import org.springframework.cloud.client.circuitbreaker.CircuitBreaker;
import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;
import org.springframework.cloud.client.loadbalancer.LoadBalancerClient;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.net.SocketTimeoutException;
import java.time.LocalDate;
import java.util.function.Function;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class TrainerWorkloadClientTest {

    private static final WorkloadEvent EVENT = new WorkloadEvent(
            "John.Doe", "John", "Doe", true, LocalDate.of(2026, 12, 30), 60, ActionType.ADD);

    private final LoadBalancerClient loadBalancer = mock(LoadBalancerClient.class);
    private final JwtService jwtService = mock(JwtService.class);
    private MockRestServiceServer server;
    private TrainerWorkloadClient client;

    @SuppressWarnings("unchecked")
    @BeforeEach
    void setUp() {
        CircuitBreakerFactory<?, ?> factory = mock(CircuitBreakerFactory.class);
        CircuitBreaker passThrough = new CircuitBreaker() {
            @Override
            public <T> T run(Supplier<T> toRun, Function<Throwable, T> fallback) {
                try {
                    return toRun.get();
                } catch (RuntimeException ex) {
                    return fallback.apply(ex);
                }
            }
        };
        when(factory.create("trainerWorkload")).thenReturn(passThrough);
        when(jwtService.generateToken("gym-crm", "ROLE_SERVICE")).thenReturn("service-token");

        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        client = new TrainerWorkloadClient(loadBalancer, factory, jwtService, builder);
    }

    private void registerInstance() {
        when(loadBalancer.choose(TrainerWorkloadClient.SERVICE_ID)).thenReturn(
                new DefaultServiceInstance("1", TrainerWorkloadClient.SERVICE_ID, "localhost", 8081, false));
    }

    @Test
    void shouldSendTokenAndTransactionId() {
        registerInstance();
        server.expect(requestTo("http://localhost:8081/api/v1/workloads"))
                .andExpect(header("Authorization", "Bearer service-token"))
                .andExpect(header("X-Transaction-Id", "tx-1"))
                .andExpect(jsonPath("$.actionType").value("ADD"))
                .andExpect(jsonPath("$.trainingDate").value("2026-12-30"))
                .andRespond(withSuccess());
        MDC.put("transactionId", "tx-1");
        try {
            client.send(EVENT);
        } finally {
            MDC.remove("transactionId");
        }
        server.verify();
    }

    @Test
    void shouldNotFailTheCallerWhenServiceIsDownOrMissing() {
        client.send(EVENT);

        registerInstance();
        server.expect(requestTo("http://localhost:8081/api/v1/workloads")).andRespond(withServerError());
        client.send(EVENT);
        server.verify();
    }

    @Test
    void shouldHandleResponseTimeout() {
        registerInstance();
        server.expect(requestTo("http://localhost:8081/api/v1/workloads"))
                .andRespond(withException(new SocketTimeoutException("Read timed out")));

        assertDoesNotThrow(() -> client.send(EVENT));
        server.verify();
    }

    @Test
    void listenerShouldDelegateToClient() {
        TrainerWorkloadClient target = mock(TrainerWorkloadClient.class);

        new WorkloadEventListener(target).on(EVENT);

        org.mockito.Mockito.verify(target).send(EVENT);
    }
}
