package com.epam.gym.service;

import com.epam.gym.actuator.GymMetricsService;
import com.epam.gym.dao.TraineeDao;
import com.epam.gym.dao.TrainerDao;
import com.epam.gym.dao.UserDao;
import com.epam.gym.dto.request.TraineeRegistrationRequest;
import com.epam.gym.dto.request.UpdateTraineeProfileRequest;
import com.epam.gym.dto.response.CredentialsResponse;
import com.epam.gym.entity.Trainee;
import com.epam.gym.entity.Trainer;
import com.epam.gym.entity.TrainingType;
import com.epam.gym.entity.User;
import com.epam.gym.exception.AccessDeniedException;
import com.epam.gym.exception.EntityNotFoundException;
import com.epam.gym.exception.ValidationException;
import com.epam.gym.security.JwtService;
import com.epam.gym.util.CredentialsGenerator;
import com.epam.gym.util.DtoMapper;
import com.epam.gym.workload.ActionType;
import com.epam.gym.workload.WorkloadEvent;
import com.epam.gym.entity.Training;
import org.springframework.context.ApplicationEventPublisher;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TraineeServiceTest {

    private static final String SECRET = "Y3VzdG9tLWd5bS1jcm0tc2VjcmV0LWtleS1mb3Itand0LXNpZ25pbmctMjAyNi1zZWN1cmU=";

    @Mock private TraineeDao traineeDao;
    @Mock private TrainerDao trainerDao;
    @Mock private UserDao userDao;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private CredentialsGenerator credentialsGenerator;

    @Mock private ApplicationEventPublisher events;

    private TraineeService traineeService;

    @BeforeEach
    void setUp() {
        traineeService = new TraineeService(
                traineeDao, trainerDao, userDao, passwordEncoder, credentialsGenerator,
                new DtoMapper(), new GymMetricsService(new SimpleMeterRegistry()),
                new JwtService(SECRET, 60_000L), events
        );
    }

    private Trainee buildTrainee(String username, boolean active) {
        Trainee t = new Trainee();
        t.setUser(new User("Oleh", "Liashyk", username, "hashed", active));
        return t;
    }

    @Test
    void createProfile_shouldReturnGeneratedCredentialsAndToken() {
        when(credentialsGenerator.generateUsername(eq("Oleh"), eq("Liashyk"), any())).thenReturn("Oleh.Liashyk");
        when(credentialsGenerator.generatePassword()).thenReturn("Pass123456");
        when(passwordEncoder.encode("Pass123456")).thenReturn("$2a$10$hashed");
        when(traineeDao.save(any(Trainee.class))).thenAnswer(inv -> inv.getArgument(0));

        CredentialsResponse res = traineeService.createProfile(
                new TraineeRegistrationRequest("Oleh", "Liashyk", LocalDate.of(1992, 1, 1), "Varash")
        );
        assertEquals("Oleh.Liashyk", res.username());
        assertNotNull(res.token());
        verify(traineeDao).save(any(Trainee.class));
    }

    @Test
    void delete_shouldCancelOnlyUpcomingTrainings() {
        Trainee trainee = buildTrainee("Oleh.Liashyk", true);
        Trainer trainer = new Trainer();
        trainer.setUser(new User("John", "Doe", "John.Doe", "1", true));
        for (LocalDate date : List.of(LocalDate.now().minusDays(1), LocalDate.now().plusDays(1))) {
            Training training = new Training();
            training.setTrainer(trainer);
            training.setTrainingDate(date);
            training.setTrainingDuration(60);
            trainee.getTrainings().add(training);
        }
        when(traineeDao.findByUsername("Oleh.Liashyk")).thenReturn(Optional.of(trainee));

        traineeService.deleteByUsername("Oleh.Liashyk", "Oleh.Liashyk");

        verify(events).publishEvent(new WorkloadEvent("John.Doe", "John", "Doe", true,
                LocalDate.now().plusDays(1), 60, ActionType.DELETE));
        verifyNoMoreInteractions(events);
    }

    @Test
    void crudAndTrainersOperations_shouldWork() {
        Trainee trainee = buildTrainee("Oleh.Liashyk", true);
        when(traineeDao.findByUsername("Oleh.Liashyk")).thenReturn(Optional.of(trainee));
        when(traineeDao.save(trainee)).thenReturn(trainee);

        assertEquals("Oleh", traineeService.getByUsername("Oleh.Liashyk", "Oleh.Liashyk").firstName());
        assertThrows(AccessDeniedException.class, () -> traineeService.getByUsername("Oleh.Liashyk", "Other"));

        var updated = traineeService.updateProfile("Oleh.Liashyk",
                new UpdateTraineeProfileRequest("Oleh.Liashyk", "New", "Name", null, "Kyiv", false));
        assertEquals("Kyiv", updated.address());

        assertThrows(ValidationException.class, () -> traineeService.activateOrDeactivate("Oleh.Liashyk", "Oleh.Liashyk", false));
        traineeService.activateOrDeactivate("Oleh.Liashyk", "Oleh.Liashyk", true);
        assertTrue(trainee.getUser().getIsActive());

        Trainer tr1 = new Trainer();
        tr1.setUser(new User("John", "Doe", "John.Doe", "1", true));
        tr1.setSpecialization(new TrainingType(1L, "Fitness"));
        when(trainerDao.findByUsernames(Set.of("John.Doe"))).thenReturn(List.of(tr1));
        assertEquals(1, traineeService.updateTrainersList("Oleh.Liashyk", "Oleh.Liashyk", List.of("John.Doe")).size());

        when(trainerDao.findByUsernames(Set.of("Missing"))).thenReturn(List.of());
        assertThrows(EntityNotFoundException.class, () -> traineeService.updateTrainersList("Oleh.Liashyk", "Oleh.Liashyk", List.of("Missing")));

        traineeService.deleteByUsername("Oleh.Liashyk", "Oleh.Liashyk");
        verify(traineeDao).delete(trainee);
    }
}
