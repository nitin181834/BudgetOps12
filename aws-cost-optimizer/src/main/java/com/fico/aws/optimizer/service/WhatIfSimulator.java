package com.fico.aws.optimizer.service;

import com.fico.aws.optimizer.model.Recommendation;
import com.fico.aws.optimizer.model.Resource;
import com.fico.aws.optimizer.model.WhatIfScenario;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * What-If Scenario Simulator
 *
 * Simulates the impact of applying recommendations
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class WhatIfSimulator {

    public WhatIfScenario simulateScenario(List<Resource> resources, List<Recommendation> recommendations) {
        log.info("Simulating what-if scenario with {} resources and {} recommendations",
                resources.size(), recommendations.size());

        // Calculate current state
        WhatIfScenario.CurrentState currentState = calculateCurrentState(resources);

        // Calculate projected state after applying recommendations
        WhatIfScenario.ProjectedState projectedState = calculateProjectedState(currentState, recommendations);

        // Perform risk analysis
        WhatIfScenario.RiskAnalysis riskAnalysis = analyzeRisk(recommendations);

        return WhatIfScenario.builder()
                .scenarioId(UUID.randomUUID().toString())
                .name("Cost Optimization Scenario")
                .description(String.format("Applying %d recommendations to %d resources",
                        recommendations.size(), resources.size()))
                .scenarioType(recommendations.size() > 1 ?
                        WhatIfScenario.ScenarioType.MULTIPLE_RESOURCES :
                        WhatIfScenario.ScenarioType.SINGLE_RESOURCE)
                .resourceIds(resources.stream().map(Resource::getResourceId).collect(Collectors.toList()))
                .recommendationIds(recommendations.stream()
                        .map(Recommendation::getRecommendationId)
                        .collect(Collectors.toList()))
                .currentState(currentState)
                .projectedState(projectedState)
                .riskAnalysis(riskAnalysis)
                .createdAt(LocalDateTime.now())
                .simulatedAt(LocalDateTime.now())
                .createdBy("System")
                .build();
    }

    private WhatIfScenario.CurrentState calculateCurrentState(List<Resource> resources) {
        Double monthlySpend = resources.stream()
                .mapToDouble(r -> r.getMonthlyCost() != null ? r.getMonthlyCost() : 0.0)
                .sum();

        Map<String, Integer> resourceCounts = resources.stream()
                .collect(Collectors.groupingBy(
                        r -> r.getResourceType().name(),
                        Collectors.collectingAndThen(Collectors.counting(), Long::intValue)
                ));

        Map<String, Double> utilizationMetrics = new HashMap<>();
        utilizationMetrics.put("averageCPU", resources.stream()
                .filter(r -> r.getCpuUtilization() != null)
                .mapToDouble(Resource::getCpuUtilization)
                .average()
                .orElse(0.0));

        return WhatIfScenario.CurrentState.builder()
                .monthlySpend(monthlySpend)
                .annualSpend(monthlySpend * 12)
                .activeResources(resources.size())
                .resourceCountByType(resourceCounts)
                .utilizationMetrics(utilizationMetrics)
                .build();
    }

    private WhatIfScenario.ProjectedState calculateProjectedState(
            WhatIfScenario.CurrentState currentState,
            List<Recommendation> recommendations
    ) {
        Double monthlySavings = recommendations.stream()
                .mapToDouble(r -> r.getMonthlySavings() != null ? r.getMonthlySavings() : 0.0)
                .sum();

        Double projectedMonthlySpend = currentState.getMonthlySpend() - monthlySavings;
        Double savingsPercentage = (monthlySavings / currentState.getMonthlySpend()) * 100;

        long resourcesTerminated = recommendations.stream()
                .filter(r -> r.getOptimizationType() == Recommendation.OptimizationType.TERMINATE_IDLE)
                .count();

        long resourcesModified = recommendations.size() - resourcesTerminated;

        String summary = String.format(
                "Projected savings of $%.2f/month (%.1f%%) by terminating %d resources and modifying %d resources",
                monthlySavings, savingsPercentage, resourcesTerminated, resourcesModified
        );

        return WhatIfScenario.ProjectedState.builder()
                .monthlySpend(projectedMonthlySpend)
                .annualSpend(projectedMonthlySpend * 12)
                .monthlySavings(monthlySavings)
                .annualSavings(monthlySavings * 12)
                .savingsPercentage(savingsPercentage)
                .activeResources(currentState.getActiveResources() - (int) resourcesTerminated)
                .resourcesTerminated((int) resourcesTerminated)
                .resourcesModified((int) resourcesModified)
                .projectedUtilization(new HashMap<>())
                .summary(summary)
                .build();
    }

    private WhatIfScenario.RiskAnalysis analyzeRisk(List<Recommendation> recommendations) {
        // Calculate risk scores for each category
        double performanceRiskScore = calculatePerformanceRisk(recommendations);
        double availabilityRiskScore = calculateAvailabilityRisk(recommendations);
        double complexityRiskScore = calculateComplexityRisk(recommendations);
        double businessRiskScore = calculateBusinessRisk(recommendations);

        // Overall risk (weighted average)
        double overallRisk = (performanceRiskScore * 0.30 +
                availabilityRiskScore * 0.30 +
                complexityRiskScore * 0.25 +
                businessRiskScore * 0.15);

        WhatIfScenario.RiskAnalysis.RiskLevel riskLevel = determineRiskLevel(overallRisk);

        List<String> mitigations = generateMitigations(recommendations);

        return WhatIfScenario.RiskAnalysis.builder()
                .overallRiskScore(overallRisk)
                .riskLevel(riskLevel)
                .performanceRisk(WhatIfScenario.PerformanceRisk.builder()
                        .score(performanceRiskScore)
                        .impact("Performance may be affected by resource resizing")
                        .affectedMetrics(List.of("CPU", "Memory", "IOPS"))
                        .mitigation("Monitor performance metrics closely after changes")
                        .build())
                .availabilityRisk(WhatIfScenario.AvailabilityRisk.builder()
                        .score(availabilityRiskScore)
                        .requiresDowntime(hasDowntimeRequirement(recommendations))
                        .estimatedDowntimeMinutes(calculateTotalDowntime(recommendations))
                        .affectedServices(List.of("Application servers", "Database services"))
                        .mitigation("Schedule changes during maintenance window")
                        .build())
                .complexityRisk(WhatIfScenario.ComplexityRisk.builder()
                        .score(complexityRiskScore)
                        .numberOfSteps(recommendations.size() * 3)
                        .numberOfDependencies(recommendations.size())
                        .dependencies(List.of("Snapshot creation", "Instance state management"))
                        .mitigation("Execute changes in phases")
                        .build())
                .businessRisk(WhatIfScenario.BusinessRisk.builder()
                        .score(businessRiskScore)
                        .businessImpact("Temporary service disruption possible")
                        .affectedApplications(List.of("Production workloads"))
                        .mitigation("Test in non-production environment first")
                        .build())
                .riskMitigations(mitigations)
                .rollbackComplexity("MEDIUM - Snapshots available for quick recovery")
                .estimatedRollbackMinutes(15)
                .build();
    }

    private double calculatePerformanceRisk(List<Recommendation> recommendations) {
        long rightsizingCount = recommendations.stream()
                .filter(r -> r.getOptimizationType() == Recommendation.OptimizationType.RIGHTSIZING)
                .count();

        return Math.min(rightsizingCount * 15.0, 100.0); // 15 points per rightsizing
    }

    private double calculateAvailabilityRisk(List<Recommendation> recommendations) {
        long downtimeRequired = recommendations.stream()
                .filter(r -> Boolean.TRUE.equals(r.getRequiresDowntime()))
                .count();

        return Math.min(downtimeRequired * 20.0, 100.0);
    }

    private double calculateComplexityRisk(List<Recommendation> recommendations) {
        long complexRecommendations = recommendations.stream()
                .filter(r -> r.getComplexity() == Recommendation.ImplementationComplexity.COMPLEX ||
                        r.getComplexity() == Recommendation.ImplementationComplexity.VERY_COMPLEX)
                .count();

        return Math.min(complexRecommendations * 25.0, 100.0);
    }

    private double calculateBusinessRisk(List<Recommendation> recommendations) {
        long highPriority = recommendations.stream()
                .filter(r -> r.getPriority() == Recommendation.Priority.CRITICAL ||
                        r.getPriority() == Recommendation.Priority.HIGH)
                .count();

        return Math.min(highPriority * 10.0, 100.0);
    }

    private WhatIfScenario.RiskAnalysis.RiskLevel determineRiskLevel(double score) {
        if (score <= 20) return WhatIfScenario.RiskAnalysis.RiskLevel.VERY_LOW;
        if (score <= 40) return WhatIfScenario.RiskAnalysis.RiskLevel.LOW;
        if (score <= 60) return WhatIfScenario.RiskAnalysis.RiskLevel.MEDIUM;
        if (score <= 80) return WhatIfScenario.RiskAnalysis.RiskLevel.HIGH;
        return WhatIfScenario.RiskAnalysis.RiskLevel.VERY_HIGH;
    }

    private boolean hasDowntimeRequirement(List<Recommendation> recommendations) {
        return recommendations.stream().anyMatch(r -> Boolean.TRUE.equals(r.getRequiresDowntime()));
    }

    private int calculateTotalDowntime(List<Recommendation> recommendations) {
        return recommendations.stream()
                .filter(r -> Boolean.TRUE.equals(r.getRequiresDowntime()))
                .mapToInt(r -> r.getEstimatedDurationMinutes() != null ? r.getEstimatedDurationMinutes() : 10)
                .sum();
    }

    private List<String> generateMitigations(List<Recommendation> recommendations) {
        List<String> mitigations = new ArrayList<>();
        mitigations.add("Create snapshots before all changes");
        mitigations.add("Test changes in non-production environment");
        mitigations.add("Execute during maintenance window");
        mitigations.add("Monitor system metrics closely post-implementation");
        mitigations.add("Have rollback plan ready");
        return mitigations;
    }
}
