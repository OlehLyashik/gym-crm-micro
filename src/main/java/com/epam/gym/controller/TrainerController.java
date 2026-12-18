package com.epam.gym.controller;

import com.epam.gym.dto.request.ActivateUserRequest;
import com.epam.gym.dto.request.TrainerRegistrationRequest;
import com.epam.gym.dto.request.UpdateTrainerProfileRequest;
import com.epam.gym.dto.response.*;
import com.epam.gym.exception.ValidationException;
import com.epam.gym.facade.TrainerFacade;
import io.swagger.v3.oas.annotations.Operation;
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
@RequestMapping("/api/v1/trainers")
@Tag(name = "Trainers", description = "Trainer registration, profile, and trainings management")
public class TrainerController {

    private final TrainerFacade trainerFacade;

    public TrainerController(TrainerFacade trainerFacade) {
        this.trainerFacade = trainerFacade;
    }

    @PostMapping
    @SecurityRequirements
    @Operation(summary = "Register Trainer", description = "Creates a new trainer profile, generates username/password, and returns a JWT Bearer token")
    public ResponseEntity<CredentialsResponse> registerTrainer(
            @Valid @RequestBody TrainerRegistrationRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(trainerFacade.createProfile(request));
    }

    @GetMapping("/{username}")
    @Operation(summary = "Get Trainer Profile")
    public ResponseEntity<TrainerProfileResponse> getTrainerProfile(
            Authentication authentication,
            @PathVariable("username") String username
    ) {
        return ResponseEntity.ok(trainerFacade.getByUsername(authentication.getName(), username));
    }

    @PutMapping("/{username}")
    @Operation(summary = "Update Trainer Profile")
    public ResponseEntity<UpdateTrainerProfileResponse> updateTrainerProfile(
            Authentication authentication,
            @PathVariable("username") String username,
            @Valid @RequestBody UpdateTrainerProfileRequest request
    ) {
        if (!username.equals(request.username())) {
            throw new ValidationException("Path username and body username must match");
        }
        return ResponseEntity.ok(trainerFacade.updateProfile(authentication.getName(), request));
    }

    @GetMapping("/{username}/trainings")
    @Operation(summary = "Get Trainer Trainings List")
    public ResponseEntity<List<TrainerTrainingResponse>> getTrainerTrainings(
            Authentication authentication,
            @PathVariable("username") String username,
            @RequestParam(value = "periodFrom", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate periodFrom,
            @RequestParam(value = "periodTo", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate periodTo,
            @RequestParam(value = "traineeName", required = false) String traineeName
    ) {
        return ResponseEntity.ok(
                trainerFacade.getTrainerTrainings(authentication.getName(), username, periodFrom, periodTo, traineeName)
        );
    }

    @PatchMapping("/{username}/status")
    @Operation(summary = "Activate/De-Activate Trainer")
    public ResponseEntity<Void> activateOrDeactivateTrainer(
            Authentication authentication,
            @PathVariable("username") String username,
            @Valid @RequestBody ActivateUserRequest request
    ) {
        if (!username.equals(request.username())) {
            throw new ValidationException("Path username and body username must match");
        }
        trainerFacade.activateOrDeactivate(authentication.getName(), username, request.isActive());
        return ResponseEntity.ok().build();
    }
}
