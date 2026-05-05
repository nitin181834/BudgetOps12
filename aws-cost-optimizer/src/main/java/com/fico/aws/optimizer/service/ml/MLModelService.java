package com.fico.aws.optimizer.service.ml;

import com.fico.aws.optimizer.model.Recommendation;
import com.fico.aws.optimizer.model.Resource;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

/**
 * ML Model Service - Main Orchestrator
 *
 * Coordinates all ML-based enhancements to the recommendation engine
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class MLModelService {

    private final TimeSeriesForecastService forecastService;
    private final AnomalyDetectionService anomalyService;
    private final ConfidencePredictionService confidenceService;

    @Value("${ml.enabled:false}")
    private boolean mlEnabled;

    @Value("${ml.time-series-forecast.min-data-points:168}")
    private Integer minDataPoints;

    /**
     * Enrich resource with ML predictions
     */
    public Resource enrichWithMLPredictions(Resource resource) {
        if (!mlEnabled) {
            log.debug("ML disabled, skipping enrichment for resource {}", resource.getResourceId());
            return resource;
        }

        try {
            log.debug("Enriching resource {} with ML predictions", resource.getResourceId());

            // 1. Time-series forecasting (requires minimum data)
            if (resource.getCpuTimeSeries() != null &&
                resource.getCpuTimeSeries().size() >= minDataPoints) {

                var forecast = forecastService.forecastUsage(
                    resource.getCpuTimeSeries(),
                    7 // Forecast 7 days ahead
                );

                resource.setPredictedPeakCpu(forecast.getPredictedMax());
                resource.setHasSeasonalPattern(forecast.getHasSeasonality());

                log.debug("Forecast for {}: peak={}, seasonal={}",
                    resource.getResourceId(),
                    forecast.getPredictedMax(),
                    forecast.getHasSeasonality());
            } else {
                log.debug("Insufficient data for forecasting resource {} (need {}, have {})",
                    resource.getResourceId(),
                    minDataPoints,
                    resource.getCpuTimeSeries() != null ? resource.getCpuTimeSeries().size() : 0);
            }

            // 2. Anomaly detection
            boolean isAnomaly = anomalyService.detectAnomaly(resource);
            resource.setIsAnomaly(isAnomaly);

            if (isAnomaly) {
                log.info("Anomaly detected for resource {}", resource.getResourceId());
            }

            // 3. ML-based confidence adjustment
            Double mlConfidence = confidenceService.predictConfidence(resource);
            resource.setMlConfidenceScore(mlConfidence);

            log.debug("ML enrichment complete for {}: confidence={}",
                resource.getResourceId(), mlConfidence);

            return resource;

        } catch (Exception e) {
            log.error("ML enrichment failed for resource {}: {}",
                resource.getResourceId(), e.getMessage(), e);
            // Graceful degradation - return resource without ML enhancements
            return resource;
        }
    }

    /**
     * Rank recommendations using ML
     */
    public List<Recommendation> rankRecommendations(List<Recommendation> candidates) {
        if (!mlEnabled) {
            return candidates;
        }

        try {
            log.debug("Ranking {} recommendations using ML", candidates.size());

            // Score and re-rank based on ML-adjusted confidence
            return candidates.stream()
                .sorted(Comparator
                    .comparing((Recommendation rec) ->
                        rec.getConfidenceScore().getOverallScore())
                    .reversed()
                    .thenComparing(Recommendation::getMonthlySavings, Comparator.reverseOrder())
                )
                .collect(Collectors.toList());

        } catch (Exception e) {
            log.error("ML ranking failed: {}", e.getMessage(), e);
            return candidates;
        }
    }

    /**
     * Check if ML is enabled
     */
    public boolean isMLEnabled() {
        return mlEnabled;
    }
}
