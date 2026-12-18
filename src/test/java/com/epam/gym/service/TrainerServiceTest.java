package com.epam.gym.service;

import com.epam.gym.actuator.GymMetricsService;
import com.epam.gym.dao.TraineeDao;
import com.epam.gym.dao.TrainerDao;
import com.epam.gym.dao.TrainingTypeDao;
import com.epam.gym.dao.UserDao;
import com.epam.gym.dto.request.TrainerRegistrationRequest;
import com.epam.gym.dto.request.UpdateTrainerProfileRequest;
import com.epam.gym.entity.Trainer;
import com.epam.gym.entity.TrainingType;
import com.epam.gym.entity.User;
import com.epam.gym.exception.EntityNotFoundException;
import com.epam.gym.security.JwtService;
import com.epam.gym.util.CredentialsGenerator;
import com.epam.gym.util.DtoMapper;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TrainerServiceTest {

    private static final String SECRET = "Y3VzdG9tLWd5bS1jcm0tc2VjcmV0LWtleS1mb3Itand0LXNpZ25pbmctMjAyNi1zZWN1cmU=";

    @Mock private TrainerDao trainerDao;
    @Mock private TraineeDao traineeDao;
    @Mock private TrainingTypeDao trainingTypeDao;
    @Mock private UserDao userDao;
    @Mock private AuthService authService;
    @Mock private CredentialsGenerator credentialsGenerator;

    private TrainerService trainerService;

    @BeforeEach
    void setUp() {
        trainerService = new TrainerService(
                trainerDao, trainingTypeDao, userDao, authService, credentialsGenerator,
                new DtoMapper(), traineeDao, new GymMetricsService(new SimpleMeterRegistry()),
                new JwtService(SECRET, 60_000L)
        );
    }

    @Test
    void createUpdateAndQueryTrainer_shouldWork() {
        when(trainingTypeDao.findById(1L)).thenReturn(Optional.of(new TrainingType(1L, "Fitness")));
        when(credentialsGenerator.generateUsername(eq("John"), eq("Doe"), any())).thenReturn("John.Doe");
        when(credentialsGenerator.generatePassword()).thenReturn("Secret1234");
        when(authService.hashPassword("Secret1234")).thenReturn("$2a$10$hashed");

        var creds = trainerService.createProfile(new TrainerRegistrationRequest("John", "Doe", 1L));
        assertEquals("John.Doe", creds.username());
        assertNotNull(creds.token());

        when(trainingTypeDao.findById(99L)).thenReturn(Optional.empty());
        assertThrows(EntityNotFoundException.class, () -> trainerService.createProfile(new TrainerRegistrationRequest("John", "Doe", 99L)));

        Trainer trainer = new Trainer();
        trainer.setUser(new User("John", "Doe", "John.Doe", "hashed", true));
        trainer.setSpecialization(new TrainingType(1L, "Fitness"));
        when(trainerDao.findByUsername("John.Doe")).thenReturn(Optional.of(trainer));
        when(trainerDao.save(trainer)).thenReturn(trainer);

        assertEquals("Fitness", trainerService.getByUsername("John.Doe", "John.Doe").specializationName());
        var updated = trainerService.updateProfile("John.Doe", new UpdateTrainerProfileRequest("John.Doe", "Jane", "Smith", 2L, false));
        assertEquals("Fitness", updated.specializationName());

        trainerService.activateOrDeactivate("John.Doe", "John.Doe", true);
        assertTrue(trainer.getUser().getIsActive());

        when(trainerDao.findNotAssignedToTrainee("Oleh.Liashyk")).thenReturn(List.of(trainer));
        assertEquals(1, trainerService.getNotAssignedToTrainee("Oleh.Liashyk", "Oleh.Liashyk").size());
    }
}
