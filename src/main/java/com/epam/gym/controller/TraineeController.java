package com.epam.gym.controller;

import com.epam.gym.dto.request.ActivateUserRequest;
import com.epam.gym.dto.request.TraineeRegistrationRequest;
import com.epam.gym.dto.request.UpdateTraineeProfileRequest;
import com.epam.gym.dto.request.UpdateTraineeTrainersRequest;
import com.epam.gym.dto.response.*;
import com.epam.gym.exception.ValidationException;
import com.epam.gym.facade.TraineeFacade;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@SecurityRequirement(name = "bearerAuth")
@RequestMapping("/api/v1/trainees")
@Tag(name = "Trainees", description = "Trainee registration, profile, trainers, and trainings management")
public class TraineeController {

    private final TraineeFacade traineeFacade;

    public TraineeController(TraineeFacade traineeFacade) {
        this.traineeFacade = traineeFacade;
    }

    @PostMapping
    @SecurityRequirements
    @Operation(summary = "Register Trainee", description = "Creates a new trainee profile, generates username/password, and returns a JWT Bearer token")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Trainee registered successfully"),
            @ApiResponse(responseCode = "400", description = "Validation failed")
    })
    public ResponseEntity<CredentialsResponse> registerTrainee(
            @Valid @RequestBody TraineeRegistrationRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(traineeFacade.createProfile(request));
    }

    @GetMapping("/{username}")
    @Operation(summary = "Get Trainee Profile")
    public ResponseEntity<TraineeProfileResponse> getTraineeProfile(
            Authentication authentication,
            @PathVariable("username") String username
    ) {
        return ResponseEntity.ok(traineeFacade.getByUsername(authentication.getName(), username));
    }

    @PutMapping("/{username}")
    @Operation(summary = "Update Trainee Profile")
    public ResponseEntity<UpdateTraineeProfileResponse> updateTraineeProfile(
            Authentication authentication,
            @PathVariable("username") String username,
            @Valid @RequestBody UpdateTraineeProfileRequest request
    ) {
        if (!username.equals(request.username())) {
            throw new ValidationException("Path username and body username must match");
        }
        return ResponseEntity.ok(traineeFacade.updateProfile(authentication.getName(), request));
    }

    @DeleteMapping("/{username}")
    @Operation(summary = "Delete Trainee Profile")
    public ResponseEntity<Void> deleteTraineeProfile(
            Authentication authentication,
            @PathVariable("username") String username
    ) {
        traineeFacade.deleteByUsername(authentication.getName(), username);
        return ResponseEntity.ok().build();
    }

    @GetMapping("/{username}/unassigned-trainers")
    @Operation(summary = "Get Unassigned Active Trainers")
    public ResponseEntity<List<TrainerSummaryResponse>> getNotAssignedTrainers(
            Authentication authentication,
            @PathVariable("username") String username
    ) {
        return ResponseEntity.ok(traineeFacade.getNotAssignedToTrainee(authentication.getName(), username));
    }

    @PutMapping("/{username}/trainers")
    @Operation(summary = "Update Trainee's Trainer List")
    public ResponseEntity<List<TrainerSummaryResponse>> updateTraineeTrainers(
            Authentication authentication,
            @PathVariable("username") String username,
            @Valid @RequestBody UpdateTraineeTrainersRequest request
    ) {
        if (!username.equals(request.traineeUsername())) {
            throw new ValidationException("Path username and body traineeUsername must match");
        }
        return ResponseEntity.ok(
                traineeFacade.updateTrainersList(authentication.getName(), username, request.trainerUsernames())
        );
    }

    @GetMapping("/{username}/trainings")
    @Operation(summary = "Get Trainee Trainings List")
    public ResponseEntity<List<TraineeTrainingResponse>> getTraineeTrainings(
            Authentication authentication,
            @PathVariable("username") String username,
            @RequestParam(value = "periodFrom", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate periodFrom,
            @RequestParam(value = "periodTo", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate periodTo,
            @RequestParam(value = "trainerName", required = false) String trainerName,
            @RequestParam(value = "trainingType", required = false) String trainingType
    ) {
        return ResponseEntity.ok(
                traineeFacade.getTraineeTrainings(authentication.getName(), username, periodFrom, periodTo, trainerName, trainingType)
        );
    }

    @PatchMapping("/{username}/status")
    @Operation(summary = "Activate/De-Activate Trainee")
    public ResponseEntity<Void> activateOrDeactivateTrainee(
            Authentication authentication,
            @PathVariable("username") String username,
            @Valid @RequestBody ActivateUserRequest request
    ) {
        if (!username.equals(request.username())) {
            throw new ValidationException("Path username and body username must match");
        }
        traineeFacade.activateOrDeactivate(authentication.getName(), username, request.isActive());
        return ResponseEntity.ok().build();
    }
}
