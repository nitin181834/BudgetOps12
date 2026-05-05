package com.fico.aws.optimizer.controller;

import com.fico.aws.optimizer.model.Recommendation;
import com.fico.aws.optimizer.model.Resource;
import com.fico.aws.optimizer.service.RecommendationEngine;
import com.fico.aws.optimizer.service.analyzer.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Recommendation Controller
 *
 * Endpoints for cost optimization recommendations
 */
@RestController
@RequestMapping("/api/recommendations")
@Tag(name = "Recommendations", description = "Cost optimization recommendation endpoints")
@Slf4j
@RequiredArgsConstructor
@CrossOrigin(origins = "*")
public class RecommendationController {

    private final RecommendationEngine recommendationEngine;
    private final EC2AnalyzerService ec2AnalyzerService;
    private final RDSAnalyzerService rdsAnalyzerService;
    private final EBSAnalyzerService ebsAnalyzerService;
    private final S3AnalyzerService s3AnalyzerService;
    private final DynamoDBAnalyzerService dynamoDBAnalyzerService;

    @GetMapping
    @Operation(summary = "Get all recommendations", description = "Generate cost optimization recommendations for all resources")
    public ResponseEntity<Map<String, Object>> getAllRecommendations(
            @RequestHeader(value = "X-AWS-Profile", required = false, defaultValue = "default") String profile,
            @RequestHeader(value = "X-AWS-Region", required = false, defaultValue = "us-east-1") String region) {
        log.info("Generating cost optimization recommendations with profile: {}, region: {}", profile, region);

        try {
            // Analyze all resources
            List<Resource> allResources = new ArrayList<>();
            allResources.addAll(ec2AnalyzerService.analyzeAllInstances(profile, region));
            allResources.addAll(rdsAnalyzerService.analyzeAllInstances(profile, region));
            allResources.addAll(ebsAnalyzerService.analyzeAllVolumes(profile, region));
            allResources.addAll(s3AnalyzerService.analyzeAllBuckets(profile, region));
            allResources.addAll(dynamoDBAnalyzerService.analyzeAllTables(profile, region));

            // Generate recommendations
            List<Recommendation> recommendations = recommendationEngine.generateRecommendations(allResources);

            // Calculate potential savings
            double totalMonthlySavings = recommendations.stream()
                    .mapToDouble(r -> r.getMonthlySavings() != null ? r.getMonthlySavings() : 0.0)
                    .sum();

            double totalAnnualSavings = totalMonthlySavings * 12;

            // Group by priority
            Map<Recommendation.Priority, Long> byPriority = recommendations.stream()
                    .collect(Collectors.groupingBy(Recommendation::getPriority, Collectors.counting()));

            // Group by optimization type
            Map<Recommendation.OptimizationType, Long> byType = recommendations.stream()
                    .collect(Collectors.groupingBy(Recommendation::getOptimizationType, Collectors.counting()));

            Map<String, Object> response = Map.of(
                    "success", true,
                    "totalRecommendations", recommendations.size(),
                    "recommendations", recommendations,
                    "summary", Map.of(
                            "totalMonthlySavings", totalMonthlySavings,
                            "totalAnnualSavings", totalAnnualSavings,
                            "byPriority", byPriority,
                            "byType", byType,
                            "averageConfidence", recommendations.stream()
                                    .mapToDouble(r -> r.getConfidenceScore().getOverallScore())
                                    .average()
                                    .orElse(0.0)
                    )
            );

            return ResponseEntity.ok(response);

        } catch (Exception e) {
            log.error("Error generating recommendations: {}", e.getMessage(), e);
            return ResponseEntity.internalServerError().body(Map.of(
                    "success", false,
                    "error", e.getMessage()
            ));
        }
    }

    @GetMapping("/high-priority")
    @Operation(summary = "Get high-priority recommendations", description = "Get only critical and high-priority recommendations")
    public ResponseEntity<List<Recommendation>> getHighPriorityRecommendations(
            @RequestHeader(value = "X-AWS-Profile", required = false, defaultValue = "default") String profile,
            @RequestHeader(value = "X-AWS-Region", required = false, defaultValue = "us-east-1") String region) {
        log.info("Getting high-priority recommendations with profile: {}, region: {}", profile, region);

        List<Resource> allResources = new ArrayList<>();
        allResources.addAll(ec2AnalyzerService.analyzeAllInstances(profile, region));
        allResources.addAll(rdsAnalyzerService.analyzeAllInstances(profile, region));
        allResources.addAll(ebsAnalyzerService.analyzeAllVolumes(profile, region));

        List<Recommendation> recommendations = recommendationEngine.generateRecommendations(allResources);

        List<Recommendation> highPriority = recommendations.stream()
                .filter(r -> r.getPriority() == Recommendation.Priority.CRITICAL ||
                        r.getPriority() == Recommendation.Priority.HIGH)
                .collect(Collectors.toList());

        return ResponseEntity.ok(highPriority);
    }

    @GetMapping("/quick-wins")
    @Operation(summary = "Get quick win recommendations", description = "Get low-complexity, high-savings recommendations")
    public ResponseEntity<List<Recommendation>> getQuickWins(
            @RequestHeader(value = "X-AWS-Profile", required = false, defaultValue = "default") String profile,
            @RequestHeader(value = "X-AWS-Region", required = false, defaultValue = "us-east-1") String region) {
        log.info("Getting quick win recommendations with profile: {}, region: {}", profile, region);

        List<Resource> allResources = new ArrayList<>();
        allResources.addAll(ec2AnalyzerService.analyzeAllInstances(profile, region));
        allResources.addAll(ebsAnalyzerService.analyzeAllVolumes(profile, region));

        List<Recommendation> recommendations = recommendationEngine.generateRecommendations(allResources);

        List<Recommendation> quickWins = recommendations.stream()
                .filter(r -> r.getComplexity() == Recommendation.ImplementationComplexity.SIMPLE &&
                        r.getMonthlySavings() != null && r.getMonthlySavings() > 20.0)
                .sorted((a, b) -> Double.compare(b.getMonthlySavings(), a.getMonthlySavings()))
                .collect(Collectors.toList());

        return ResponseEntity.ok(quickWins);
    }

    @GetMapping("/{recommendationId}")
    @Operation(summary = "Get specific recommendation", description = "Get details of a specific recommendation")
    public ResponseEntity<Recommendation> getRecommendation(@PathVariable String recommendationId) {
        log.info("Getting recommendation: {}", recommendationId);

        // In production, would retrieve from cache/database
        // For demo, returning mock response

        return ResponseEntity.notFound().build();
    }

    @PostMapping("/{recommendationId}/simulate")
    @Operation(summary = "Simulate recommendation", description = "Simulate the impact of applying a recommendation without making actual changes")
    public ResponseEntity<Map<String, Object>> simulateRecommendation(
            @PathVariable String recommendationId,
            @RequestHeader(value = "X-AWS-Profile", required = false, defaultValue = "default") String profile,
            @RequestHeader(value = "X-AWS-Region", required = false, defaultValue = "us-east-1") String region) {
        log.info("Simulating recommendation: {} with profile: {}, region: {}", recommendationId, profile, region);

        try {
            // In a real implementation, this would:
            // 1. Fetch the recommendation from cache/database
            // 2. Analyze current resource state
            // 3. Calculate projected impact
            // 4. Run cost projections
            // 5. Assess risks

            // For now, return a simulated response
            Map<String, Object> simulationResult = Map.of(
                    "success", true,
                    "recommendationId", recommendationId,
                    "message", "Simulation completed successfully",
                    "simulation", Map.of(
                            "currentState", Map.of(
                                    "monthlyCost", 150.00,
                                    "performance", "Normal",
                                    "utilization", 15.5
                            ),
                            "projectedState", Map.of(
                                    "monthlyCost", 75.00,
                                    "performance", "Normal",
                                    "utilization", 30.0
                            ),
                            "impact", Map.of(
                                    "costReduction", 50.0,
                                    "monthlySavings", 75.00,
                                    "annualSavings", 900.00,
                                    "performanceImpact", "None",
                                    "riskLevel", "LOW"
                            ),
                            "recommendation", Map.of(
                                    "action", "Downsize or terminate resource",
                                    "rollbackPlan", "Keep snapshot available for 30 days",
                                    "estimatedDowntime", "None for downsize, 5 minutes for terminate"
                            )
                    )
            );

            log.info("Simulation completed for recommendation: {}", recommendationId);
            return ResponseEntity.ok(simulationResult);

        } catch (Exception e) {
            log.error("Error simulating recommendation {}: {}", recommendationId, e.getMessage(), e);
            return ResponseEntity.internalServerError().body(Map.of(
                    "success", false,
                    "error", e.getMessage()
            ));
        }
    }
}
