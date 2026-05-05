package com.fico.aws.optimizer.service.ml;

import com.fico.aws.optimizer.model.OptimizationHistory;
import com.fico.aws.optimizer.model.Recommendation;
import com.fico.aws.optimizer.repository.OptimizationHistoryRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

/**
 * ML Feedback Service
 *
 * Records recommendation outcomes for ML model retraining and continuous improvement.
 * Captures success/failure data, actual savings, and rollback reasons to improve
 * future confidence predictions and recommendation accuracy.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class MLFeedbackService {

    private final OptimizationHistoryRepository historyRepository;
    private final ConfidencePredictionService confidenceService;

    @Value("${ml.confidence-prediction.min-training-samples:100}")
    private Integer minTrainingSamples;

    @Value("${ml.confidence-prediction.retrain-interval-hours:24}")
    private Integer retrainIntervalHours;

    /**
     * Record recommendation outcome for ML retraining
     *
     * @param recommendationId Recommendation identifier
     * @param recommendation Original recommendation object
     * @param wasImplemented Whether recommendation was executed
     * @param wasSuccessful Whether execution succeeded
     * @param isDryRun Whether this was a test run
     * @param actualSavings Actual cost savings achieved
     * @param executedBy User who executed the recommendation
     * @param message Result message
     * @param errors Error details if failed
     */
    public void recordRecommendationOutcome(
            String recommendationId,
            Recommendation recommendation,
            boolean wasImplemented,
            boolean wasSuccessful,
            boolean isDryRun,
            Double actualSavings,
            String executedBy,
            String message,
            String errors) {

        try {
            String executionId = UUID.randomUUID().toString();
            LocalDateTime startedAt = LocalDateTime.now();
            LocalDateTime completedAt = LocalDateTime.now();

            OptimizationHistory history = OptimizationHistory.builder()
                    .executionId(executionId)
                    .recommendationId(recommendationId)
                    .resourceId(recommendation.getResourceId())
                    .resourceType(recommendation.getResourceType().toString())
                    .optimizationType(recommendation.getOptimizationType().toString())
                    .status(wasSuccessful ? "COMPLETED" : "FAILED")
                    .isDryRun(isDryRun)
                    .success(wasSuccessful)
                    .message(message)
                    .preExecutionState(recommendation.getCurrentConfiguration())
                    .postExecutionState(recommendation.getRecommendedConfiguration())
                    .monthlySavings(actualSavings != null ? actualSavings : recommendation.getMonthlySavings())
                    .annualSavings(actualSavings != null ? actualSavings * 12 : recommendation.getAnnualSavings())
                    .startedAt(startedAt)
                    .completedAt(completedAt)
                    .durationSeconds((int) ChronoUnit.SECONDS.between(startedAt, completedAt))
                    .executedBy(executedBy)
                    .errors(errors)
                    .build();

            historyRepository.save(history);

            log.info("Recorded recommendation outcome: executionId={}, recommendationId={}, success={}, savings=${}",
                    executionId, recommendationId, wasSuccessful, actualSavings);

            // Log ML training data availability
            long totalRecords = historyRepository.count();
            if (totalRecords % 10 == 0) {
                log.info("ML training data: {} total outcomes recorded", totalRecords);
            }

        } catch (Exception e) {
            log.error("Failed to record recommendation outcome for {}: {}",
                    recommendationId, e.getMessage(), e);
        }
    }

    /**
     * Simplified method for recording basic outcomes
     */
    public void recordOutcome(String recommendationId, Recommendation recommendation,
                              boolean wasSuccessful, Double actualSavings) {
        recordRecommendationOutcome(
                recommendationId,
                recommendation,
                true,  // wasImplemented
                wasSuccessful,
                false, // isDryRun
                actualSavings,
                "system",
                wasSuccessful ? "Optimization completed successfully" : "Optimization failed",
                null
        );
    }

    /**
     * Record dry-run/simulation outcome
     */
    public void recordDryRunOutcome(String recommendationId, Recommendation recommendation) {
        recordRecommendationOutcome(
                recommendationId,
                recommendation,
                false, // wasImplemented
                true,  // wasSuccessful (dry-run succeeded)
                true,  // isDryRun
                null,
                "system",
                "Dry-run simulation completed",
                null
        );
    }

    /**
     * Trigger model retraining based on new data
     * Runs daily at 2 AM (configurable via ml.confidence-prediction.retrain-cron)
     */
    @Scheduled(cron = "${ml.confidence-prediction.retrain-cron:0 0 2 * * ?}")
    public void retrainModels() {
        log.info("Starting scheduled ML model retraining...");

        try {
            // Get recent history for training
            LocalDateTime cutoffDate = LocalDateTime.now().minus(retrainIntervalHours, ChronoUnit.HOURS);
            List<OptimizationHistory> recentHistory = historyRepository.findRecentHistory(cutoffDate);

            // Get all history for comprehensive training
            List<OptimizationHistory> allHistory = historyRepository.findAll();

            if (allHistory.size() < minTrainingSamples) {
                log.warn("Insufficient data for ML retraining: {} samples (minimum: {})",
                        allHistory.size(), minTrainingSamples);
                return;
            }

            log.info("Retraining ML models with {} total samples ({} recent)",
                    allHistory.size(), recentHistory.size());

            // Calculate training metrics
            long successCount = historyRepository.countBySuccessTrue();
            long failureCount = historyRepository.countBySuccessFalse();
            Double totalSavings = historyRepository.calculateTotalMonthlySavings();

            log.info("Training data summary: {} successful, {} failed, ${} total monthly savings",
                    successCount, failureCount, totalSavings);

            // Trigger confidence model retraining
            confidenceService.trainModel(allHistory);

            log.info("ML model retraining completed successfully");

        } catch (Exception e) {
            log.error("Error during ML model retraining: {}", e.getMessage(), e);
        }
    }

    /**
     * Get training data statistics
     */
    public TrainingDataStats getTrainingDataStats() {
        long totalRecords = historyRepository.count();
        long successCount = historyRepository.countBySuccessTrue();
        long failureCount = historyRepository.countBySuccessFalse();
        Double totalMonthlySavings = historyRepository.calculateTotalMonthlySavings();
        Double totalAnnualSavings = historyRepository.calculateTotalAnnualSavings();

        double successRate = totalRecords > 0 ? (double) successCount / totalRecords * 100.0 : 0.0;

        boolean sufficientData = totalRecords >= minTrainingSamples;

        return TrainingDataStats.builder()
                .totalRecords(totalRecords)
                .successfulOptimizations(successCount)
                .failedOptimizations(failureCount)
                .successRate(successRate)
                .totalMonthlySavings(totalMonthlySavings)
                .totalAnnualSavings(totalAnnualSavings)
                .sufficientForTraining(sufficientData)
                .minSamplesRequired(minTrainingSamples)
                .build();
    }

    /**
     * Manual trigger for model retraining (for testing or admin use)
     */
    public void triggerManualRetraining() {
        log.info("Manual ML model retraining triggered");
        retrainModels();
    }

    /**
     * Get recent optimization history for analysis
     */
    public List<OptimizationHistory> getRecentHistory(int days) {
        LocalDateTime startDate = LocalDateTime.now().minus(days, ChronoUnit.DAYS);
        return historyRepository.findRecentHistory(startDate);
    }

    /**
     * Get optimization history for a specific resource
     */
    public List<OptimizationHistory> getResourceHistory(String resourceId) {
        return historyRepository.findByResourceId(resourceId);
    }

    /**
     * Training Data Statistics
     */
    @lombok.Data
    @lombok.Builder
    public static class TrainingDataStats {
        private Long totalRecords;
        private Long successfulOptimizations;
        private Long failedOptimizations;
        private Double successRate;
        private Double totalMonthlySavings;
        private Double totalAnnualSavings;
        private Boolean sufficientForTraining;
        private Integer minSamplesRequired;
    }
}
