package com.fico.aws.optimizer.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Optimization History Entity (JPA/H2)
 */
@Entity
@Table(name = "optimization_history")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OptimizationHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String executionId;

    @Column(nullable = false)
    private String recommendationId;

    @Column(nullable = false)
    private String resourceId;

    @Column(nullable = false)
    private String resourceType;

    @Column(nullable = false)
    private String optimizationType;

    @Column(nullable = false)
    private String status;

    @Column(nullable = false)
    private Boolean isDryRun;

    @Column(nullable = false)
    private Boolean success;

    private String message;

    @Column(columnDefinition = "TEXT")
    private String preExecutionState;

    @Column(columnDefinition = "TEXT")
    private String postExecutionState;

    private Double monthlySavings;
    private Double annualSavings;

    @Column(nullable = false)
    private LocalDateTime startedAt;

    private LocalDateTime completedAt;

    private Integer durationSeconds;

    private String executedBy;
    private String approvedBy;

    @Column(columnDefinition = "TEXT")
    private String errors;

    @Column(columnDefinition = "TEXT")
    private String warnings;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }
}
