package com.epam.gym.workload.service;

import com.epam.gym.workload.dto.ActionType;
import com.epam.gym.workload.dto.WorkloadRequest;
import com.epam.gym.workload.entity.TrainerWorkload;
import com.epam.gym.workload.exception.EntityNotFoundException;
import com.epam.gym.workload.repository.TrainerWorkloadRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class WorkloadServiceTest {

    private final TrainerWorkloadRepository repository = mock(TrainerWorkloadRepository.class);
    private final TrainerWorkload trainer = new TrainerWorkload("John.Doe");
    private WorkloadService service;

    @BeforeEach
    void setUp() {
        service = new WorkloadService(repository, mock(PlatformTransactionManager.class));
    }

    private static WorkloadRequest request(int minutes, ActionType action) {
        return new WorkloadRequest("John.Doe", "John", "Doe", true, LocalDate.of(2026, 12, 10), minutes, action);
    }

    @Test
    void shouldAccumulateAndNeverGoBelowZero() {
        when(repository.findByUsername("John.Doe")).thenReturn(Optional.of(trainer));

        service.apply(request(60, ActionType.ADD));
        service.apply(request(30, ActionType.ADD));
        assertEquals(90, service.getMonthlyDuration("John.Doe", 2026, 12).trainingSummaryDuration());

        service.apply(request(100, ActionType.DELETE));
        assertEquals(0, service.getMonthlyDuration("John.Doe", 2026, 12).trainingSummaryDuration());
    }

    @Test
    void shouldIgnoreDeleteForUnknownTrainer() {
        when(repository.findByUsername("John.Doe")).thenReturn(Optional.empty());

        service.apply(request(60, ActionType.DELETE));

        verify(repository, never()).save(any());
        assertThrows(EntityNotFoundException.class, () -> service.getWorkload("John.Doe"));
    }
}
