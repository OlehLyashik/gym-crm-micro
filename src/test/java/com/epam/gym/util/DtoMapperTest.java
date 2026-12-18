package com.epam.gym.util;

import com.epam.gym.dto.response.*;
import com.epam.gym.entity.Trainee;
import com.epam.gym.entity.Trainer;
import com.epam.gym.entity.Training;
import com.epam.gym.entity.TrainingType;
import com.epam.gym.entity.User;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class DtoMapperTest {

    private final DtoMapper mapper = new DtoMapper();

    private static final TrainingType FITNESS = new TrainingType(1L, "Fitness");
    private static final TrainingType YOGA = new TrainingType(2L, "Yoga");

    private static Trainer trainer(String username, String firstName, String lastName, TrainingType type) {
        Trainer trainer = new Trainer();
        trainer.setUser(new User(firstName, lastName, username, "pw", true));
        trainer.setSpecialization(type);
        return trainer;
    }

    private static Trainee trainee(String username, String firstName, String lastName) {
        Trainee trainee = new Trainee();
        trainee.setUser(new User(firstName, lastName, username, "pw", true));
        trainee.setDateOfBirth(LocalDate.of(1992, 1, 1));
        trainee.setAddress("Varash");
        return trainee;
    }

    @Test
    void toTrainerSummary_shouldMapUserAndSpecialization() {
        TrainerSummaryResponse res = mapper.toTrainerSummary(trainer("John.Doe", "John", "Doe", FITNESS));

        assertEquals("John.Doe", res.username());
        assertEquals("John", res.firstName());
        assertEquals("Doe", res.lastName());
        assertEquals(1L, res.specializationId());
        assertEquals("Fitness", res.specializationName());
    }

    @Test
    void toTraineeSummary_shouldMapUserFields() {
        TraineeSummaryResponse res = mapper.toTraineeSummary(trainee("Oleh.Liashyk", "Oleh", "Liashyk"));

        assertEquals("Oleh.Liashyk", res.username());
        assertEquals("Oleh", res.firstName());
        assertEquals("Liashyk", res.lastName());
    }

    @Test
    void toTraineeProfile_shouldMapFieldsAndSortTrainersByUsername() {
        Trainee trainee = trainee("Oleh.Liashyk", "Oleh", "Liashyk");
        trainee.setTrainers(new HashSet<>(List.of(
                trainer("zed.zed", "Zed", "Zed", YOGA),
                trainer("alice.a", "Alice", "A", FITNESS)
        )));

        TraineeProfileResponse res = mapper.toTraineeProfile(trainee);

        assertEquals("Oleh", res.firstName());
        assertEquals("Liashyk", res.lastName());
        assertEquals(LocalDate.of(1992, 1, 1), res.dateOfBirth());
        assertEquals("Varash", res.address());
        assertTrue(res.isActive());
        assertEquals(List.of("alice.a", "zed.zed"),
                res.trainers().stream().map(TrainerSummaryResponse::username).toList());
    }

    @Test
    void toTraineeProfile_shouldHandleNoTrainers() {
        TraineeProfileResponse res = mapper.toTraineeProfile(trainee("Oleh.Liashyk", "Oleh", "Liashyk"));

        assertTrue(res.trainers().isEmpty());
    }

    @Test
    void toUpdateTraineeProfile_shouldIncludeUsernameAndSortedTrainers() {
        Trainee trainee = trainee("Oleh.Liashyk", "Oleh", "Liashyk");
        trainee.setTrainers(new HashSet<>(List.of(
                trainer("b.b", "B", "B", FITNESS),
                trainer("a.a", "A", "A", YOGA)
        )));
        trainee.getUser().setIsActive(false);

        UpdateTraineeProfileResponse res = mapper.toUpdateTraineeProfile(trainee);

        assertEquals("Oleh.Liashyk", res.username());
        assertEquals("Varash", res.address());
        assertFalse(res.isActive());
        assertEquals(List.of("a.a", "b.b"),
                res.trainers().stream().map(TrainerSummaryResponse::username).toList());
    }

    @Test
    void toTrainerProfile_shouldMapFieldsAndSortTraineesByUsername() {
        Trainer trainer = trainer("John.Doe", "John", "Doe", FITNESS);
        Set<Trainee> trainees = new HashSet<>(List.of(
                trainee("zoe.z", "Zoe", "Z"),
                trainee("adam.a", "Adam", "A")
        ));
        trainer.setTrainees(trainees);

        TrainerProfileResponse res = mapper.toTrainerProfile(trainer);

        assertEquals("John", res.firstName());
        assertEquals("Doe", res.lastName());
        assertEquals(1L, res.specializationId());
        assertEquals("Fitness", res.specializationName());
        assertTrue(res.isActive());
        assertEquals(List.of("adam.a", "zoe.z"),
                res.trainees().stream().map(TraineeSummaryResponse::username).toList());
    }

    @Test
    void toUpdateTrainerProfile_shouldIncludeUsernameAndSortedTrainees() {
        Trainer trainer = trainer("John.Doe", "John", "Doe", YOGA);
        trainer.setTrainees(new HashSet<>(List.of(
                trainee("m.m", "M", "M"),
                trainee("c.c", "C", "C")
        )));

        UpdateTrainerProfileResponse res = mapper.toUpdateTrainerProfile(trainer);

        assertEquals("John.Doe", res.username());
        assertEquals(2L, res.specializationId());
        assertEquals("Yoga", res.specializationName());
        assertEquals(List.of("c.c", "m.m"),
                res.trainees().stream().map(TraineeSummaryResponse::username).toList());
    }

    private Training training() {
        Training training = new Training();
        training.setTrainee(trainee("Oleh.Liashyk", "Oleh", "Liashyk"));
        training.setTrainer(trainer("John.Doe", "John", "Doe", FITNESS));
        training.setTrainingName("Morning Cardio");
        training.setTrainingType(FITNESS);
        training.setTrainingDate(LocalDate.of(2026, 12, 4));
        training.setTrainingDuration(60);
        return training;
    }

    @Test
    void toTraineeTraining_shouldUseTrainerFullName() {
        TraineeTrainingResponse res = mapper.toTraineeTraining(training());

        assertEquals("Morning Cardio", res.trainingName());
        assertEquals(LocalDate.of(2026, 12, 4), res.trainingDate());
        assertEquals("Fitness", res.trainingType());
        assertEquals(60, res.trainingDuration());
        assertEquals("John Doe", res.trainerName());
    }

    @Test
    void toTrainerTraining_shouldUseTraineeFullName() {
        TrainerTrainingResponse res = mapper.toTrainerTraining(training());

        assertEquals("Morning Cardio", res.trainingName());
        assertEquals(LocalDate.of(2026, 12, 4), res.trainingDate());
        assertEquals("Fitness", res.trainingType());
        assertEquals(60, res.trainingDuration());
        assertEquals("Oleh Liashyk", res.traineeName());
    }

    @Test
    void toTrainingType_shouldMapIdAndName() {
        TrainingTypeResponse res = mapper.toTrainingType(YOGA);

        assertEquals(2L, res.id());
        assertEquals("Yoga", res.trainingType());
    }
}