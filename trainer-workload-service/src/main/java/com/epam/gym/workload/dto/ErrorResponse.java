package com.epam.gym.workload.dto;

public record ErrorResponse(String timestamp, int status, String error, String message, String transactionId) {}
