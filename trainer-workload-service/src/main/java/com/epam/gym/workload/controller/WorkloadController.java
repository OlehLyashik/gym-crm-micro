package com.epam.gym.workload.controller;

import com.epam.gym.workload.dto.MonthlyDurationResponse;
import com.epam.gym.workload.dto.WorkloadRequest;
import com.epam.gym.workload.dto.WorkloadResponse;
import com.epam.gym.workload.service.WorkloadService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@Tag(name = "Trainer workload")
@RequestMapping("/api/v1/workloads")
public class WorkloadController {

    private final WorkloadService service;

    public WorkloadController(WorkloadService service) {
        this.service = service;
    }

    @Operation(summary = "Add or delete training duration (service token only)")
    @PostMapping
    public ResponseEntity<Void> accept(@Valid @RequestBody WorkloadRequest request) {
        service.apply(request);
        return ResponseEntity.ok().build();
    }

    @Operation(summary = "Summary of a trainer by years and months")
    @GetMapping("/{username}")
    public WorkloadResponse get(Authentication authentication, @PathVariable("username") String username) {
        checkReader(authentication, username);
        return service.getWorkload(username);
    }

    @Operation(summary = "Training duration of a trainer in one month")
    @GetMapping("/{username}/years/{year}/months/{month}")
    public MonthlyDurationResponse getMonth(
            Authentication authentication,
            @PathVariable("username") String username,
            @PathVariable("year") int year,
            @PathVariable("month") @Min(1) @Max(12) int month
    ) {
        checkReader(authentication, username);
        return service.getMonthlyDuration(username, year, month);
    }

    /** Services may read any trainer, a trainer only their own summary. */
    private static void checkReader(Authentication authentication, String username) {
        boolean isService = authentication.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_SERVICE"));
        if (!isService && !authentication.getName().equals(username)) {
            throw new AccessDeniedException("Access denied to another trainer's workload");
        }
    }
}
