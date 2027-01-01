package com.epam.gym.service;

import com.epam.gym.actuator.GymMetricsService;
import com.epam.gym.dao.TraineeDao;
import com.epam.gym.dao.TrainerDao;
import com.epam.gym.dao.UserDao;
import com.epam.gym.dto.request.TraineeRegistrationRequest;
import com.epam.gym.dto.request.UpdateTraineeProfileRequest;
import com.epam.gym.dto.response.CredentialsResponse;
import com.epam.gym.dto.response.TraineeProfileResponse;
import com.epam.gym.dto.response.TrainerSummaryResponse;
import com.epam.gym.dto.response.UpdateTraineeProfileResponse;
import com.epam.gym.entity.Trainee;
import com.epam.gym.entity.Trainer;
import com.epam.gym.entity.User;
import com.epam.gym.exception.AccessDeniedException;
import com.epam.gym.exception.EntityNotFoundException;
import com.epam.gym.exception.ValidationException;
import com.epam.gym.security.JwtService;
import com.epam.gym.util.CredentialsGenerator;
import com.epam.gym.util.DtoMapper;
import com.epam.gym.workload.ActionType;
import com.epam.gym.workload.WorkloadEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class TraineeService {

    private static final Logger log = LoggerFactory.getLogger(TraineeService.class);

    private final TraineeDao traineeDao;
    private final TrainerDao trainerDao;
    private final UserDao userDao;
    private final PasswordEncoder passwordEncoder;
    private final CredentialsGenerator credentialsGenerator;
    private final DtoMapper dtoMapper;
    private final GymMetricsService metricsService;
    private final JwtService jwtService;
    private final ApplicationEventPublisher events;

    public TraineeService(
            TraineeDao traineeDao,
            TrainerDao trainerDao,
            UserDao userDao,
            PasswordEncoder passwordEncoder,
            CredentialsGenerator credentialsGenerator,
            DtoMapper dtoMapper,
            GymMetricsService metricsService,
            JwtService jwtService,
            ApplicationEventPublisher events
    ) {
        this.traineeDao = traineeDao;
        this.trainerDao = trainerDao;
        this.userDao = userDao;
        this.passwordEncoder = passwordEncoder;
        this.credentialsGenerator = credentialsGenerator;
        this.dtoMapper = dtoMapper;
        this.metricsService = metricsService;
        this.jwtService = jwtService;
        this.events = events;
    }

    @Transactional
    public CredentialsResponse createProfile(TraineeRegistrationRequest request) {
        if (trainerDao.existsByFirstNameAndLastName(request.firstName(), request.lastName())) {
            throw new ValidationException("Cannot register as both trainer and trainee");
        }

        String username = credentialsGenerator.generateUsername(request.firstName(), request.lastName(), userDao::existsByUsername);
        String rawPassword = credentialsGenerator.generatePassword();
        String hashedPassword = passwordEncoder.encode(rawPassword);

        User user = new User(request.firstName().trim(), request.lastName().trim(), username, hashedPassword, true);
        Trainee trainee = new Trainee();
        trainee.setUser(user);
        trainee.setDateOfBirth(request.dateOfBirth());
        trainee.setAddress(request.address());

        traineeDao.save(trainee);
        metricsService.incrementTraineeRegistrations();
        String token = jwtService.generateToken(username, "ROLE_TRAINEE");
        log.info("Created Trainee profile with username: {}", username);
        return new CredentialsResponse(username, rawPassword, token);
    }

    @Transactional(readOnly = true)
    public TraineeProfileResponse getByUsername(String authUsername, String targetUsername) {
        if (targetUsername == null || !authUsername.equals(targetUsername)) {
            throw new AccessDeniedException("Access denied to another trainee profile");
        }
        Trainee trainee = traineeDao.findByUsername(targetUsername)
                .orElseThrow(() -> new EntityNotFoundException("Trainee not found: " + targetUsername));
        return dtoMapper.toTraineeProfile(trainee);
    }

    @Transactional
    public UpdateTraineeProfileResponse updateProfile(String authUsername, UpdateTraineeProfileRequest request) {
        if (!authUsername.equals(request.username())) {
            throw new AccessDeniedException("Cannot update another trainee's profile");
        }
        Trainee trainee = traineeDao.findByUsername(authUsername)
                .orElseThrow(() -> new EntityNotFoundException("Trainee not found: " + authUsername));

        User user = trainee.getUser();
        user.setFirstName(request.firstName().trim());
        user.setLastName(request.lastName().trim());
        user.setIsActive(request.isActive());
        trainee.setDateOfBirth(request.dateOfBirth());
        trainee.setAddress(request.address());

        Trainee updated = traineeDao.save(trainee);
        log.info("Updated Trainee profile: {}", authUsername);
        return dtoMapper.toUpdateTraineeProfile(updated);
    }

    @Transactional
    public void activateOrDeactivate(String authUsername, String targetUsername, boolean active) {
        if (!authUsername.equals(targetUsername)) {
            throw new AccessDeniedException("Access denied to modify another trainee status");
        }
        Trainee trainee = traineeDao.findByUsername(authUsername)
                .orElseThrow(() -> new EntityNotFoundException("Trainee not found: " + authUsername));
        Boolean current = trainee.getUser().getIsActive();
        if (Objects.equals(current, active)) {
            throw new ValidationException("Trainee is already in state isActive=" + active);
        }
        trainee.getUser().setIsActive(active);
        traineeDao.save(trainee);
        log.info("Changed trainee {} isActive status to {}", authUsername, active);
    }

    @Transactional
    public void deleteByUsername(String authUsername, String targetUsername) {
        if (!authUsername.equals(targetUsername)) {
            throw new AccessDeniedException("Access denied to delete another trainee profile");
        }
        Trainee trainee = traineeDao.findByUsername(authUsername)
                .orElseThrow(() -> new EntityNotFoundException("Trainee not found: " + authUsername));
        // Deleting a trainee cancels the sessions that have not taken place yet.
        // Past sessions were really worked, so they stay in the trainers' summaries.
        LocalDate today = LocalDate.now();
        trainee.getTrainings().stream()
                .filter(training -> !training.getTrainingDate().isBefore(today))
                .forEach(training -> events.publishEvent(WorkloadEvent.of(training, ActionType.DELETE)));
        traineeDao.delete(trainee);
        log.info("Hard-deleted Trainee profile and cascaded trainings for username: {}", authUsername);
    }

    @Transactional
    public List<TrainerSummaryResponse> updateTrainersList(
            String authUsername,
            String targetUsername,
            List<String> trainerUsernamesList
    ) {
        if (!authUsername.equals(targetUsername)) {
            throw new AccessDeniedException("Access denied to update another trainee's trainers");
        }
        Trainee trainee = traineeDao.findByUsername(authUsername)
                .orElseThrow(() -> new EntityNotFoundException("Trainee not found: " + authUsername));

        Set<String> trainerUsernames = new HashSet<>(trainerUsernamesList);
        List<Trainer> trainers = trainerDao.findByUsernames(trainerUsernames);
        if (trainers.size() != trainerUsernames.size()) {
            Set<String> foundUsernames = trainers.stream()
                    .map(t -> t.getUser().getUsername())
                    .collect(Collectors.toSet());
            List<String> missing = trainerUsernames.stream()
                    .filter(u -> !foundUsernames.contains(u))
                    .toList();
            throw new EntityNotFoundException("Trainers not found: " + missing);
        }

        trainee.setTrainers(new HashSet<>(trainers));
        Trainee updated = traineeDao.save(trainee);
        log.info("Updated trainers list for trainee: {}", authUsername);
        return dtoMapper.toUpdateTraineeProfile(updated).trainers();
    }
}
