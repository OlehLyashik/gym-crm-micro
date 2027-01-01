package com.epam.gym.workload.service;

import com.epam.gym.workload.dto.ActionType;
import com.epam.gym.workload.dto.MonthlyDurationResponse;
import com.epam.gym.workload.dto.WorkloadRequest;
import com.epam.gym.workload.dto.WorkloadResponse;
import com.epam.gym.workload.entity.MonthlyWorkload;
import com.epam.gym.workload.entity.TrainerWorkload;
import com.epam.gym.workload.exception.EntityNotFoundException;
import com.epam.gym.workload.repository.TrainerWorkloadRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Comparator;
import java.util.List;
import java.util.TreeMap;
import java.util.stream.Collectors;

@Service
public class WorkloadService {

    private static final Logger log = LoggerFactory.getLogger(WorkloadService.class);

    private final TrainerWorkloadRepository repository;
    private final TransactionTemplate transaction;

    public WorkloadService(TrainerWorkloadRepository repository, PlatformTransactionManager transactionManager) {
        this.repository = repository;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    /**
     * Synchronized around the whole transaction so that parallel requests cannot lose updates.
     * This is enough because the database is in memory, i.e. private to this instance.
     */
    public synchronized void apply(WorkloadRequest request) {
        transaction.executeWithoutResult(status -> update(request));
    }

    private void update(WorkloadRequest request) {
        String username = request.trainerUsername();
        TrainerWorkload trainer = repository.findByUsername(username).orElse(null);
        if (trainer == null) {
            if (request.actionType() == ActionType.DELETE) {
                log.warn("DELETE ignored: no workload stored for trainer {}", username);
                return;
            }
            trainer = new TrainerWorkload(username);
        }
        trainer.updateProfile(request.trainerFirstName(), request.trainerLastName(), request.isActive());

        int year = request.trainingDate().getYear();
        int month = request.trainingDate().getMonthValue();
        MonthlyWorkload summary = find(trainer, year, month);
        if (request.actionType() == ActionType.ADD) {
            if (summary == null) {
                summary = new MonthlyWorkload(trainer, year, month);
                trainer.getMonths().add(summary);
            }
            summary.add(request.trainingDuration());
        } else if (summary != null) {
            summary.subtract(request.trainingDuration());
        } else {
            log.warn("DELETE ignored: trainer {} has no workload for {}-{}", username, year, month);
        }
        repository.save(trainer);
        log.info("Workload {} of {} min for trainer {} in {}-{}",
                request.actionType(), request.trainingDuration(), username, year, month);
    }

    public WorkloadResponse getWorkload(String username) {
        return transaction.execute(status -> {
            TrainerWorkload trainer = load(username);
            List<WorkloadResponse.YearSummary> years = trainer.getMonths().stream()
                    .collect(Collectors.groupingBy(MonthlyWorkload::getYear, TreeMap::new, Collectors.toList()))
                    .entrySet().stream()
                    .map(entry -> new WorkloadResponse.YearSummary(entry.getKey(), entry.getValue().stream()
                            .sorted(Comparator.comparingInt(MonthlyWorkload::getMonth))
                            .map(m -> new WorkloadResponse.MonthSummary(m.getMonth(), m.getDuration()))
                            .toList()))
                    .toList();
            return new WorkloadResponse(trainer.getUsername(), trainer.getFirstName(),
                    trainer.getLastName(), trainer.isActive(), years);
        });
    }

    /** A month without trainings has a duration of zero. */
    public MonthlyDurationResponse getMonthlyDuration(String username, int year, int month) {
        return transaction.execute(status -> {
            MonthlyWorkload summary = find(load(username), year, month);
            long duration = summary == null ? 0 : summary.getDuration();
            return new MonthlyDurationResponse(username, year, month, duration);
        });
    }

    private TrainerWorkload load(String username) {
        return repository.findByUsername(username)
                .orElseThrow(() -> new EntityNotFoundException("No workload for trainer: " + username));
    }

    private static MonthlyWorkload find(TrainerWorkload trainer, int year, int month) {
        return trainer.getMonths().stream()
                .filter(m -> m.getYear() == year && m.getMonth() == month)
                .findFirst()
                .orElse(null);
    }
}
