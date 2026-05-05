package com.fico.aws.optimizer.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Optimization Execution Result
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ExecutionResult {

    private String executionId;
    private String recommendationId;
    private String resourceId;
    private ExecutionStatus status;

    // Execution details
    private Boolean isDryRun;
    private LocalDateTime startedAt;
    private LocalDateTime completedAt;
    private Integer durationSeconds;

    // Pre-execution state
    private String snapshotId;
    private Map<String, Object> preExecutionState;

    // Post-execution state
    private Map<String, Object> postExecutionState;

    // Results
    private Boolean success;
    private String message;
    private List<ExecutionStep> steps;
    private List<String> errors;
    private List<String> warnings;

    // Cost impact (actual)
    private Double actualMonthlySavings;
    private Double projectedMonthlySavings;
    private Double savingsAccuracy;        // Percentage accuracy

    // Rollback information
    private Boolean rollbackAvailable;
    private String rollbackProcedure;
    private LocalDateTime rollbackExpiresAt;

    // Audit trail
    private String executedBy;
    private String approvedBy;
    private String reason;
    private Map<String, Object> metadata;

    public enum ExecutionStatus {
        PENDING,
        VALIDATING,
        CREATING_SNAPSHOT,
        EXECUTING,
        COMPLETED,
        FAILED,
        ROLLED_BACK,
        PARTIALLY_COMPLETED
    }

    /**
     * Individual Execution Step
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ExecutionStep {
        private Integer stepNumber;
        private String stepName;
        private String description;
        private StepStatus status;
        private LocalDateTime startedAt;
        private LocalDateTime completedAt;
        private Integer durationSeconds;
        private String result;
        private String errorMessage;

        public enum StepStatus {
            PENDING,
            IN_PROGRESS,
            COMPLETED,
            FAILED,
            SKIPPED
        }
    }
}
