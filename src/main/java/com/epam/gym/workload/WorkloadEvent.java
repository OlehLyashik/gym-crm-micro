package com.epam.gym.workload;

import com.epam.gym.entity.Training;
import com.epam.gym.entity.User;
import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.LocalDate;

/** A plain snapshot, so that it can be sent after the database transaction is over. */
public record WorkloadEvent(
        String trainerUsername,
        String trainerFirstName,
        String trainerLastName,
        Boolean isActive,
        @JsonFormat(shape = JsonFormat.Shape.STRING) LocalDate trainingDate,
        Integer trainingDuration,
        ActionType actionType
) {
    public static WorkloadEvent of(Training training, ActionType actionType) {
        User user = training.getTrainer().getUser();
        return new WorkloadEvent(user.getUsername(), user.getFirstName(), user.getLastName(), user.getIsActive(),
                training.getTrainingDate(), training.getTrainingDuration(), actionType);
    }
}
