package com.fico.aws.optimizer.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * What-If Scenario Simulation
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WhatIfScenario {

    private String scenarioId;
    private String name;
    private String description;
    private ScenarioType scenarioType;

    // Scenario configuration
    private List<String> resourceIds;
    private List<String> recommendationIds;
    private Map<String, Object> customParameters;

    // Current state
    private CurrentState currentState;

    // Projected state
    private ProjectedState projectedState;

    // Risk analysis
    private RiskAnalysis riskAnalysis;

    // Timestamps
    private LocalDateTime createdAt;
    private LocalDateTime simulatedAt;
    private String createdBy;

    public enum ScenarioType {
        SINGLE_RESOURCE,
        MULTIPLE_RESOURCES,
        BULK_OPTIMIZATION,
        CUSTOM
    }

    /**
     * Current State Snapshot
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CurrentState {
        private Double monthlySpend;
        private Double annualSpend;
        private Integer activeResources;
        private Map<String, Integer> resourceCountByType;
        private Map<String, Double> utilizationMetrics;
    }

    /**
     * Projected State After Changes
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ProjectedState {
        private Double monthlySpend;
        private Double annualSpend;
        private Double monthlySavings;
        private Double annualSavings;
        private Double savingsPercentage;
        private Integer activeResources;
        private Integer resourcesTerminated;
        private Integer resourcesModified;
        private Map<String, Double> projectedUtilization;
        private String summary;
    }

    /**
     * Risk Analysis
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RiskAnalysis {
        private Double overallRiskScore;      // 0-100
        private RiskLevel riskLevel;

        // Specific risks
        private PerformanceRisk performanceRisk;
        private AvailabilityRisk availabilityRisk;
        private ComplexityRisk complexityRisk;
        private BusinessRisk businessRisk;

        private List<String> riskMitigations;
        private String rollbackComplexity;
        private Integer estimatedRollbackMinutes;

        public enum RiskLevel {
            VERY_LOW, LOW, MEDIUM, HIGH, VERY_HIGH
        }
    }

    /**
     * Performance Impact Risk
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PerformanceRisk {
        private Double score;                  // 0-100
        private String impact;                 // Description
        private List<String> affectedMetrics; // CPU, Memory, IOPS, etc.
        private String mitigation;
    }

    /**
     * Availability Impact Risk
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AvailabilityRisk {
        private Double score;
        private Boolean requiresDowntime;
        private Integer estimatedDowntimeMinutes;
        private List<String> affectedServices;
        private String mitigation;
    }

    /**
     * Implementation Complexity Risk
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ComplexityRisk {
        private Double score;
        private Integer numberOfSteps;
        private Integer numberOfDependencies;
        private List<String> dependencies;
        private String mitigation;
    }

    /**
     * Business Impact Risk
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class BusinessRisk {
        private Double score;
        private String businessImpact;
        private List<String> affectedApplications;
        private String mitigation;
    }
}
