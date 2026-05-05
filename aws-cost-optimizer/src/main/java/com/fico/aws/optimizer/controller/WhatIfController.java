package com.fico.aws.optimizer.controller;

import com.fico.aws.optimizer.model.Recommendation;
import com.fico.aws.optimizer.model.Resource;
import com.fico.aws.optimizer.model.WhatIfScenario;
import com.fico.aws.optimizer.service.WhatIfSimulator;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * What-If Scenario Controller
 *
 * Endpoints for simulating optimization scenarios
 */
@RestController
@RequestMapping("/api/what-if")
@Tag(name = "What-If Scenarios", description = "Scenario simulation endpoints")
@Slf4j
@RequiredArgsConstructor
@CrossOrigin(origins = "*")
public class WhatIfController {

    private final WhatIfSimulator whatIfSimulator;

    @PostMapping("/simulate")
    @Operation(summary = "Simulate scenario", description = "Simulate the impact of applying recommendations")
    public ResponseEntity<Map<String, Object>> simulateScenario(@RequestBody SimulationRequest request) {
        log.info("Simulating what-if scenario with {} resources and {} recommendations",
                request.getResources().size(), request.getRecommendations().size());

        try {
            WhatIfScenario scenario = whatIfSimulator.simulateScenario(
                    request.getResources(),
                    request.getRecommendations()
            );

            Map<String, Object> response = Map.of(
                    "success", true,
                    "scenario", scenario,
                    "insights", Map.of(
                            "potentialSavings", scenario.getProjectedState().getMonthlySavings(),
                            "savingsPercentage", scenario.getProjectedState().getSavingsPercentage(),
                            "riskLevel", scenario.getRiskAnalysis().getRiskLevel(),
                            "overallRiskScore", scenario.getRiskAnalysis().getOverallRiskScore(),
                            "requiresDowntime", scenario.getRiskAnalysis().getAvailabilityRisk().getRequiresDowntime(),
                            "estimatedDurationMinutes", scenario.getRiskAnalysis().getAvailabilityRisk().getEstimatedDowntimeMinutes()
                    )
            );

            return ResponseEntity.ok(response);

        } catch (Exception e) {
            log.error("Error simulating scenario: {}", e.getMessage(), e);
            return ResponseEntity.internalServerError().body(Map.of(
                    "success", false,
                    "error", e.getMessage()
            ));
        }
    }

    @Data
    public static class SimulationRequest {
        private List<Resource> resources;
        private List<Recommendation> recommendations;
    }
}
