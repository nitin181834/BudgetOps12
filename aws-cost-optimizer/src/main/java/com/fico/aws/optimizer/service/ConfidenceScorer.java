package com.fico.aws.optimizer.service;

import com.fico.aws.optimizer.model.ConfidenceScore;
import com.fico.aws.optimizer.model.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.Map;

/**
 * Confidence Score Calculator (ML-Enhanced)
 *
 * Multi-factor confidence scoring algorithm with ML blending
 */
@Service
@Slf4j
public class ConfidenceScorer {

    @Value("${ml.enabled:false}")
    private boolean mlEnabled;

    @Value("${ml.confidence-prediction.blend-weight:0.3}")
    private Double mlBlendWeight;

    public ConfidenceScore calculateConfidence(
            Resource resource,
            Double dataQuality,
            Double patternConsistency,
            Double costImpact,
            Double riskAssessment,
            Double businessImpact
    ) {
        // Calculate rule-based weighted overall score
        Double ruleBasedScore = ConfidenceScore.calculateOverallScore(
                dataQuality, patternConsistency, costImpact, riskAssessment, businessImpact
        );

        // ML-enhanced: Blend with ML confidence if available
        Double finalScore = ruleBasedScore;
        if (mlEnabled && resource.getMlConfidenceScore() != null) {
            Double mlScore = resource.getMlConfidenceScore();

            // Weighted blend: (1 - mlBlendWeight) * rule-based + mlBlendWeight * ML
            finalScore = ruleBasedScore * (1.0 - mlBlendWeight) + mlScore * mlBlendWeight;

            log.debug("Confidence blended for {}: rule={}, ml={}, final={}",
                    resource.getResourceId(), ruleBasedScore, mlScore, finalScore);
        }

        // Determine confidence level
        ConfidenceScore.ConfidenceLevel level = ConfidenceScore.calculateLevel(finalScore);

        // Calculate supporting metrics
        Integer daysOfData = resource.getCreatedAt() != null ?
                (int) ChronoUnit.DAYS.between(resource.getCreatedAt(), LocalDateTime.now()) : 30;

        // Generate explanation
        String explanation = generateExplanation(finalScore, level, dataQuality, patternConsistency, resource);

        // Factor weights
        Map<String, Double> factorWeights = new HashMap<>();
        factorWeights.put("dataQuality", 0.25);
        factorWeights.put("patternConsistency", 0.25);
        factorWeights.put("costImpact", 0.20);
        factorWeights.put("riskAssessment", 0.20);
        factorWeights.put("businessImpact", 0.10);

        return ConfidenceScore.builder()
                .overallScore(finalScore)
                .level(level)
                .dataQualityScore(dataQuality)
                .patternConsistencyScore(patternConsistency)
                .costImpactScore(costImpact)
                .riskAssessmentScore(riskAssessment)
                .businessImpactScore(businessImpact)
                .daysOfHistoricalData(Math.min(daysOfData, 30))
                .dataPointsAnalyzed(daysOfData * 24) // Hourly data points
                .patternVariability(calculateVariability(patternConsistency))
                .primaryFactorInfluence(determinePrimaryFactor(dataQuality, patternConsistency, costImpact))
                .confidenceExplanation(explanation)
                .factorWeights(factorWeights)
                .build();
    }

    private String generateExplanation(Double overallScore, ConfidenceScore.ConfidenceLevel level,
                                       Double dataQuality, Double patternConsistency, Resource resource) {
        StringBuilder explanation = new StringBuilder();

        if (overallScore >= 85) {
            explanation.append("Very high confidence based on comprehensive historical data and consistent usage patterns.");
        } else if (overallScore >= 70) {
            explanation.append("High confidence with good data quality and predictable behavior.");
        } else if (overallScore >= 55) {
            explanation.append("Medium confidence - recommendation is sound but requires validation.");
        } else if (overallScore >= 40) {
            explanation.append("Low confidence - limited historical data or variable usage patterns.");
        } else {
            explanation.append("Very low confidence - insufficient data for reliable recommendation.");
        }

        // Add ML-specific insights
        if (mlEnabled) {
            if (Boolean.TRUE.equals(resource.getHasSeasonalPattern())) {
                explanation.append(" Seasonal usage pattern detected by ML.");
            }
            if (Boolean.TRUE.equals(resource.getIsAnomaly())) {
                explanation.append(" Unusual behavior detected - recommendation delayed for investigation.");
            }
            if (resource.getPredictedPeakCpu() != null && resource.getPredictedPeakCpu() > 50.0) {
                explanation.append(String.format(" ML predicts peak CPU of %.1f%% in next 7 days.", resource.getPredictedPeakCpu()));
            }
        }

        return explanation.toString();
    }

    private Double calculateVariability(Double patternConsistency) {
        // Higher consistency = lower variability
        return 100.0 - patternConsistency;
    }

    private String determinePrimaryFactor(Double dataQuality, Double patternConsistency, Double costImpact) {
        Double maxScore = Math.max(dataQuality, Math.max(patternConsistency, costImpact));

        if (maxScore.equals(dataQuality)) {
            return "Data Quality";
        } else if (maxScore.equals(patternConsistency)) {
            return "Pattern Consistency";
        } else {
            return "Cost Impact";
        }
    }
}
