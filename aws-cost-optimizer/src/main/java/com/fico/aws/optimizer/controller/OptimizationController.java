package com.fico.aws.optimizer.controller;

import com.fico.aws.optimizer.model.ExecutionResult;
import com.fico.aws.optimizer.model.OptimizationHistory;
import com.fico.aws.optimizer.model.Recommendation;
import com.fico.aws.optimizer.repository.OptimizationHistoryRepository;
import com.fico.aws.optimizer.service.SafeExecutor;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Optimization Execution Controller
 *
 * Endpoints for executing optimizations safely
 */
@RestController
@RequestMapping("/api/optimize")
@Tag(name = "Optimization Execution", description = "Safe optimization execution endpoints")
@Slf4j
@RequiredArgsConstructor
@CrossOrigin(origins = "*")
public class OptimizationController {

    private final SafeExecutor safeExecutor;
    private final OptimizationHistoryRepository historyRepository;

    @PostMapping("/execute")
    @Operation(summary = "Execute optimization", description = "Safely execute a recommendation with snapshot and rollback support")
    public ResponseEntity<Map<String, Object>> executeOptimization(@RequestBody ExecutionRequest request) {
        log.info("Executing optimization for recommendation: {} (DryRun: {})",
                request.getRecommendation().getRecommendationId(),
                request.getIsDryRun());

        try {
            ExecutionResult result = safeExecutor.executeRecommendation(
                    request.getRecommendation(),
                    request.getIsDryRun(),
                    request.getExecutedBy()
            );

            Map<String, Object> response = Map.of(
                    "success", result.getSuccess(),
                    "executionResult", result,
                    "message", result.getMessage(),
                    "executionId", result.getExecutionId()
            );

            return ResponseEntity.ok(response);

        } catch (Exception e) {
            log.error("Error executing optimization: {}", e.getMessage(), e);
            return ResponseEntity.internalServerError().body(Map.of(
                    "success", false,
                    "error", e.getMessage()
            ));
        }
    }

    @GetMapping("/history")
    @Operation(summary = "Get optimization history", description = "Retrieve historical optimization executions")
    public ResponseEntity<Map<String, Object>> getHistory(
            @RequestParam(required = false) Integer days
    ) {
        log.info("Retrieving optimization history");

        try {
            List<OptimizationHistory> history;

            if (days != null) {
                LocalDateTime startDate = LocalDateTime.now().minusDays(days);
                history = historyRepository.findRecentHistory(startDate);
            } else {
                history = historyRepository.findAll();
            }

            Double totalMonthlySavings = historyRepository.calculateTotalMonthlySavings();
            Double totalAnnualSavings = historyRepository.calculateTotalAnnualSavings();
            Long successCount = historyRepository.countBySuccessTrue();
            Long failureCount = historyRepository.countBySuccessFalse();

            Map<String, Object> response = Map.of(
                    "success", true,
                    "history", history,
                    "summary", Map.of(
                            "totalExecutions", history.size(),
                            "successfulExecutions", successCount,
                            "failedExecutions", failureCount,
                            "totalMonthlySavings", totalMonthlySavings != null ? totalMonthlySavings : 0.0,
                            "totalAnnualSavings", totalAnnualSavings != null ? totalAnnualSavings : 0.0
                    )
            );

            return ResponseEntity.ok(response);

        } catch (Exception e) {
            log.error("Error retrieving history: {}", e.getMessage(), e);
            return ResponseEntity.internalServerError().body(Map.of(
                    "success", false,
                    "error", e.getMessage()
            ));
        }
    }

    @GetMapping("/history/{executionId}")
    @Operation(summary = "Get specific execution", description = "Get details of a specific execution")
    public ResponseEntity<OptimizationHistory> getExecution(@PathVariable String executionId) {
        log.info("Retrieving execution: {}", executionId);

        return historyRepository.findByExecutionId(executionId)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @Data
    public static class ExecutionRequest {
        private Recommendation recommendation;
        private Boolean isDryRun = true; // Default to dry-run for safety
        private String executedBy;
        private String reason;
    }
}
