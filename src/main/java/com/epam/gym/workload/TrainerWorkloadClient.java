package com.epam.gym.workload;

import com.epam.gym.filter.TransactionLoggingFilter;
import com.epam.gym.security.JwtService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;
import org.springframework.cloud.client.loadbalancer.LoadBalancerClient;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.UUID;

@Component
public class TrainerWorkloadClient {

    static final String SERVICE_ID = "trainer-workload-service";

    private static final Logger log = LoggerFactory.getLogger(TrainerWorkloadClient.class);

    private final LoadBalancerClient loadBalancer;
    private final CircuitBreakerFactory<?, ?> circuitBreakerFactory;
    private final JwtService jwtService;
    private final RestClient restClient;

    @Autowired
    public TrainerWorkloadClient(
            LoadBalancerClient loadBalancer,
            CircuitBreakerFactory<?, ?> circuitBreakerFactory,
            JwtService jwtService
    ) {
        this(loadBalancer, circuitBreakerFactory, jwtService, RestClient.builder().requestFactory(timeouts()));
    }

    TrainerWorkloadClient(
            LoadBalancerClient loadBalancer,
            CircuitBreakerFactory<?, ?> circuitBreakerFactory,
            JwtService jwtService,
            RestClient.Builder builder
    ) {
        this.loadBalancer = loadBalancer;
        this.circuitBreakerFactory = circuitBreakerFactory;
        this.jwtService = jwtService;
        this.restClient = builder.build();
    }

    public void send(WorkloadEvent event) {
        String current = MDC.get(TransactionLoggingFilter.MDC_KEY);
        String txId = current != null ? current : UUID.randomUUID().toString();

        circuitBreakerFactory.create("trainerWorkload").run(
                () -> {
                    post(event, txId);
                    return true;
                },
                failure -> {
                    // The training is already saved; keep everything needed to replay the update by hand
                    log.error("[txId={}] Workload update was NOT delivered: action={} trainer={} date={} duration={}. Cause: {}",
                            txId, event.actionType(), event.trainerUsername(), event.trainingDate(),
                            event.trainingDuration(), failure.toString());
                    return false;
                });
    }

    private void post(WorkloadEvent event, String txId) {
        ServiceInstance instance = loadBalancer.choose(SERVICE_ID);
        if (instance == null) {
            throw new IllegalStateException("No instance of " + SERVICE_ID + " is registered");
        }
        restClient.post()
                .uri(instance.getUri().resolve("/api/v1/workloads"))
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtService.generateToken("gym-crm", "ROLE_SERVICE"))
                .header(TransactionLoggingFilter.TRANSACTION_ID_HEADER, txId)
                .contentType(MediaType.APPLICATION_JSON)
                .body(event)
                .retrieve()
                .toBodilessEntity();
        log.info("Workload {} delivered for trainer {}", event.actionType(), event.trainerUsername());
    }

    private static SimpleClientHttpRequestFactory timeouts() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(2));
        factory.setReadTimeout(Duration.ofSeconds(3));
        return factory;
    }
}
