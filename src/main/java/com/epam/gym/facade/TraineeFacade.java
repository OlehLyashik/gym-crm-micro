package com.epam.gym.facade;

import com.epam.gym.dto.request.TraineeRegistrationRequest;
import com.epam.gym.dto.request.UpdateTraineeProfileRequest;
import com.epam.gym.dto.response.CredentialsResponse;
import com.epam.gym.dto.response.TraineeProfileResponse;
import com.epam.gym.dto.response.TraineeTrainingResponse;
import com.epam.gym.dto.response.TrainerSummaryResponse;
import com.epam.gym.dto.response.UpdateTraineeProfileResponse;
import com.epam.gym.service.TraineeService;
import com.epam.gym.service.TrainerService;
import com.epam.gym.service.TrainingService;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;

@Component
public class TraineeFacade {

    private final TraineeService traineeService;
    private final TrainerService trainerService;
    private final TrainingService trainingService;

    public TraineeFacade(TraineeService traineeService, TrainerService trainerService, TrainingService trainingService) {
        this.traineeService = traineeService;
        this.trainerService = trainerService;
        this.trainingService = trainingService;
    }

    public CredentialsResponse createProfile(TraineeRegistrationRequest request) {
        return traineeService.createProfile(request);
    }

    public TraineeProfileResponse getByUsername(String authUsername, String targetUsername) {
        return traineeService.getByUsername(authUsername, targetUsername);
    }

    public UpdateTraineeProfileResponse updateProfile(String authUsername, UpdateTraineeProfileRequest request) {
        return traineeService.updateProfile(authUsername, request);
    }

    public void deleteByUsername(String authUsername, String targetUsername) {
        traineeService.deleteByUsername(authUsername, targetUsername);
    }

    public List<TrainerSummaryResponse> getNotAssignedToTrainee(String authUsername, String targetUsername) {
        return trainerService.getNotAssignedToTrainee(authUsername, targetUsername);
    }

    public List<TrainerSummaryResponse> updateTrainersList(String authUsername, String targetUsername, List<String> trainerUsernames) {
        return traineeService.updateTrainersList(authUsername, targetUsername, trainerUsernames);
    }

    public List<TraineeTrainingResponse> getTraineeTrainings(String authUsername, String targetUsername, LocalDate periodFrom, LocalDate periodTo, String trainerName, String trainingType) {
        return trainingService.getTraineeTrainings(authUsername, targetUsername, periodFrom, periodTo, trainerName, trainingType);
    }

    public void activateOrDeactivate(String authUsername, String targetUsername, boolean active) {
        traineeService.activateOrDeactivate(authUsername, targetUsername, active);
    }
}
