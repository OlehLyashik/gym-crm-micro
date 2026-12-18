package com.epam.gym.facade;

import com.epam.gym.dto.request.TrainerRegistrationRequest;
import com.epam.gym.dto.request.UpdateTrainerProfileRequest;
import com.epam.gym.dto.response.CredentialsResponse;
import com.epam.gym.dto.response.TrainerProfileResponse;
import com.epam.gym.dto.response.TrainerTrainingResponse;
import com.epam.gym.dto.response.UpdateTrainerProfileResponse;
import com.epam.gym.service.TrainerService;
import com.epam.gym.service.TrainingService;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;

@Component
public class TrainerFacade {

    private final TrainerService trainerService;
    private final TrainingService trainingService;

    public TrainerFacade(TrainerService trainerService, TrainingService trainingService) {
        this.trainerService = trainerService;
        this.trainingService = trainingService;
    }

    public CredentialsResponse createProfile(TrainerRegistrationRequest request) {
        return trainerService.createProfile(request);
    }

    public TrainerProfileResponse getByUsername(String authUsername, String targetUsername) {
        return trainerService.getByUsername(authUsername, targetUsername);
    }

    public UpdateTrainerProfileResponse updateProfile(String authUsername, UpdateTrainerProfileRequest request) {
        return trainerService.updateProfile(authUsername, request);
    }

    public List<TrainerTrainingResponse> getTrainerTrainings(String authUsername, String targetUsername, LocalDate periodFrom, LocalDate periodTo, String traineeName) {
        return trainingService.getTrainerTrainings(authUsername, targetUsername, periodFrom, periodTo, traineeName);
    }

    public void activateOrDeactivate(String authUsername, String targetUsername, boolean active) {
        trainerService.activateOrDeactivate(authUsername, targetUsername, active);
    }
}
