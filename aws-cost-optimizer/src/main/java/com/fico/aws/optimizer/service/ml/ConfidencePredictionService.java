package com.fico.aws.optimizer.service.ml;

import com.fico.aws.optimizer.model.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;
import java.util.List;

/**
 * Confidence Prediction Service
 *
 * Uses ML to predict the confidence/success probability of optimization recommendations
 * based on historical outcomes and resource features.
 *
 * Current implementation: Rule-based with feature extraction
 * Future: Gradient Boosted Trees (GBM) trained on historical outcomes
 */
@Service
@Slf4j
public class ConfidencePredictionService {

    @Value("${ml.confidence-prediction.min-training-samples:100}")
    private Integer minTrainingSamples;

    private boolean modelTrained = false;

    @PostConstruct
    public void initialize() {
        log.info("Initializing Confidence Prediction Service");
        log.info("Minimum training samples: {}", minTrainingSamples);
        // TODO: Load trained GBM model or train if sufficient history exists
    }

    /**
     * Predict confidence score for a resource optimization
     *
     * @param resource Resource to evaluate
     * @return Confidence score (0-100)
     */
    public Double predictConfidence(Resource resource) {
        if (resource == null) {
            return null;
        }

        try {
            // Extract features
            double[] features = extractFeatures(resource);

            // Calculate ML-based confidence
            double confidence = calculateConfidence(features, resource);

            log.debug("ML confidence for {}: {}", resource.getResourceId(), confidence);

            return confidence;

        } catch (Exception e) {
            log.error("Error predicting confidence for resource {}: {}",
                resource.getResourceId(), e.getMessage(), e);
            return null; // Return null to fall back to rule-based confidence
        }
    }

    /**
     * Extract features from resource for ML model
     */
    private double[] extractFeatures(Resource resource) {
        // Feature engineering based on resource characteristics
        return new double[] {
            // Feature 1: CPU utilization (normalized)
            resource.getCpuUtilization() != null ? resource.getCpuUtilization() / 100.0 : 0.0,

            // Feature 2: Network utilization (normalized, log scale)
            resource.getNetworkIn() != null ?
                Math.log10(resource.getNetworkIn() + 1) / 12.0 : 0.0, // Scale to 0-1

            // Feature 3: Network out (normalized, log scale)
            resource.getNetworkOut() != null ?
                Math.log10(resource.getNetworkOut() + 1) / 12.0 : 0.0,

            // Feature 4: Time-series data availability
            resource.getCpuTimeSeries() != null && resource.getCpuTimeSeries().size() > 168 ? 1.0 : 0.0,

            // Feature 5: Time-series variance (if available)
            resource.getCpuTimeSeries() != null ?
                calculateNormalizedVariance(resource.getCpuTimeSeries()) : 0.0,

            // Feature 6: Seasonal pattern flag
            Boolean.TRUE.equals(resource.getHasSeasonalPattern()) ? 1.0 : 0.0,

            // Feature 7: Is idle flag
            Boolean.TRUE.equals(resource.getIsIdle()) ? 1.0 : 0.0,

            // Feature 8: Is underutilized flag
            Boolean.TRUE.equals(resource.getIsUnderutilized()) ? 1.0 : 0.0,

            // Feature 9: Resource age (days, normalized)
            resource.getCreatedAt() != null ?
                Math.min(java.time.temporal.ChronoUnit.DAYS.between(
                    resource.getCreatedAt(), java.time.LocalDateTime.now()) / 365.0, 1.0) : 0.0,

            // Feature 10: Monthly cost (normalized, log scale)
            resource.getMonthlyCost() != null ?
                Math.log10(resource.getMonthlyCost() + 1) / 4.0 : 0.0 // Scale to 0-1
        };
    }

    /**
     * Calculate ML-based confidence score
     */
    private double calculateConfidence(double[] features, Resource resource) {
        if (!modelTrained) {
            // Use heuristic-based confidence until model is trained
            return calculateHeuristicConfidence(features, resource);
        }

        // TODO: Use trained GBM model for prediction
        // For now, fall back to heuristic
        return calculateHeuristicConfidence(features, resource);
    }

    /**
     * Calculate heuristic-based confidence (fallback)
     */
    private double calculateHeuristicConfidence(double[] features, Resource resource) {
        double confidence = 70.0; // Base confidence

        // Adjust based on data availability
        if (features[3] > 0.0) { // Has sufficient time-series data
            confidence += 10.0;
        }

        // Adjust based on pattern consistency
        if (features[5] > 0.0) { // Has seasonal pattern
            confidence += 5.0;
        }

        // Adjust based on resource state clarity
        if (features[6] > 0.0 || features[7] > 0.0) { // Idle or underutilized
            confidence += 10.0;
        }

        // Reduce confidence for high variance (unpredictable behavior)
        if (features[4] > 0.5) { // High variance
            confidence -= 15.0;
        }

        // Adjust based on resource age (more history = more confidence)
        confidence += features[8] * 5.0;

        // Cap between 0 and 100
        return Math.max(0.0, Math.min(100.0, confidence));
    }

    /**
     * Calculate normalized variance
     */
    private double calculateNormalizedVariance(List<Double> data) {
        if (data == null || data.size() < 2) {
            return 0.0;
        }

        double mean = data.stream().mapToDouble(Double::doubleValue).average().orElse(0.0);
        double variance = data.stream()
            .mapToDouble(d -> Math.pow(d - mean, 2))
            .average()
            .orElse(0.0);

        // Normalize variance to 0-1 range (assuming max variance of 2500 for CPU %)
        return Math.min(variance / 2500.0, 1.0);
    }

    /**
     * Train model with historical data
     */
    public void trainModel(List<com.fico.aws.optimizer.model.OptimizationHistory> historicalOutcomes) {
        log.info("Training confidence prediction model with {} samples...", historicalOutcomes.size());

        if (historicalOutcomes == null || historicalOutcomes.size() < minTrainingSamples) {
            log.warn("Insufficient training data: {} samples (minimum: {})",
                historicalOutcomes != null ? historicalOutcomes.size() : 0, minTrainingSamples);
            modelTrained = false;
            return;
        }

        try {
            // TODO: Implement GBM training with Tribuo
            // For Phase 1: Use heuristic-based confidence
            // Phase 2: Train Gradient Boosted Trees on historical outcomes

            // Calculate success rate by confidence level for validation
            long highConfidenceSuccess = historicalOutcomes.stream()
                .filter(h -> h.getSuccess() && h.getMonthlySavings() != null && h.getMonthlySavings() > 0)
                .count();

            double successRate = (double) highConfidenceSuccess / historicalOutcomes.size() * 100.0;

            log.info("Model training completed - Historical success rate: {:.2f}%", successRate);

            // Mark as trained (will use enhanced heuristics until GBM implemented)
            modelTrained = true;

        } catch (Exception e) {
            log.error("Error training confidence prediction model: {}", e.getMessage(), e);
            modelTrained = false;
        }
    }

    /**
     * Check if model is trained
     */
    public boolean isModelTrained() {
        return modelTrained;
    }
}
