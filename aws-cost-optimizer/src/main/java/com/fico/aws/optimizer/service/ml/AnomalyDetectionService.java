package com.fico.aws.optimizer.service.ml;

import com.fico.aws.optimizer.model.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;
import java.util.List;

/**
 * Anomaly Detection Service
 *
 * Detects unusual resource behavior patterns that might indicate:
 * - Sudden spikes or drops in usage
 * - Irregular patterns that don't fit historical norms
 * - Potential issues that require investigation before optimization
 *
 * Current implementation: Statistical threshold-based detection
 * Future: Tribuo Isolation Forest or other ML-based anomaly detection
 */
@Service
@Slf4j
public class AnomalyDetectionService {

    @Value("${ml.anomaly-detection.anomaly-threshold:0.6}")
    private Double anomalyThreshold;

    @PostConstruct
    public void initialize() {
        log.info("Initializing Anomaly Detection Service");
        log.info("Anomaly threshold: {}", anomalyThreshold);
        // TODO: Initialize Tribuo Isolation Forest model
    }

    /**
     * Detect if a resource exhibits anomalous behavior
     *
     * @param resource Resource to analyze
     * @return true if anomaly detected, false otherwise
     */
    public boolean detectAnomaly(Resource resource) {
        if (resource == null) {
            return false;
        }

        try {
            // Calculate anomaly score based on multiple factors
            double anomalyScore = calculateAnomalyScore(resource);

            boolean isAnomaly = anomalyScore > anomalyThreshold;

            if (isAnomaly) {
                log.info("Anomaly detected for resource {}: score={}",
                    resource.getResourceId(), anomalyScore);
            }

            return isAnomaly;

        } catch (Exception e) {
            log.error("Error detecting anomaly for resource {}: {}",
                resource.getResourceId(), e.getMessage(), e);
            return false;
        }
    }

    /**
     * Calculate anomaly score (0.0 to 1.0)
     */
    private double calculateAnomalyScore(Resource resource) {
        double score = 0.0;
        int factorCount = 0;

        // Factor 1: CPU utilization anomaly
        if (resource.getCpuUtilization() != null) {
            if (resource.getCpuUtilization() > 95.0) {
                score += 1.0; // Very high CPU is anomalous
            } else if (resource.getCpuUtilization() < 1.0 && resource.getCpuTimeSeries() != null) {
                // Check if this is consistently low or a sudden drop
                double avgHistorical = calculateAverage(resource.getCpuTimeSeries());
                if (avgHistorical > 20.0) {
                    score += 0.8; // Sudden drop is anomalous
                }
            }
            factorCount++;
        }

        // Factor 2: Time-series variance anomaly
        if (resource.getCpuTimeSeries() != null && resource.getCpuTimeSeries().size() > 24) {
            double variance = calculateVariance(resource.getCpuTimeSeries());
            if (variance > 400.0) { // High variance indicates instability
                score += 0.7;
            }
            factorCount++;
        }

        // Factor 3: Network traffic anomaly
        if (resource.getNetworkIn() != null && resource.getNetworkOut() != null) {
            double totalTraffic = resource.getNetworkIn() + resource.getNetworkOut();
            if (totalTraffic > 1_000_000_000_000.0) { // > 1 TB is unusual for most instances
                score += 0.6;
            }
            factorCount++;
        }

        // Factor 4: Resource state anomaly
        if (resource.getState() != null) {
            if (resource.getState() == Resource.ResourceState.UNKNOWN) {
                score += 0.5;
                factorCount++;
            }
        }

        // Return average score across all factors
        return factorCount > 0 ? score / factorCount : 0.0;
    }

    /**
     * Calculate average of time-series data
     */
    private double calculateAverage(List<Double> data) {
        if (data == null || data.isEmpty()) {
            return 0.0;
        }
        return data.stream().mapToDouble(Double::doubleValue).average().orElse(0.0);
    }

    /**
     * Calculate variance of time-series data
     */
    private double calculateVariance(List<Double> data) {
        if (data == null || data.size() < 2) {
            return 0.0;
        }

        double mean = calculateAverage(data);
        double variance = data.stream()
            .mapToDouble(d -> Math.pow(d - mean, 2))
            .average()
            .orElse(0.0);

        return variance;
    }

    /**
     * Calculate standard deviation
     */
    private double calculateStandardDeviation(List<Double> data) {
        return Math.sqrt(calculateVariance(data));
    }
}
