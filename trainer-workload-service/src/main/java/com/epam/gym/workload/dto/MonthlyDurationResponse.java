package com.epam.gym.workload.dto;

public record MonthlyDurationResponse(String trainerUsername, int year, int month, long trainingSummaryDuration) {}
