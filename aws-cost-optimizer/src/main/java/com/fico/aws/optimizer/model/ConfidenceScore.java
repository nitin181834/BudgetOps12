package com.fico.aws.optimizer.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/**
 * Confidence Score for Recommendations
 *
 * Multi-factor confidence scoring based on:
 * - Historical data availability
 * - Usage pattern consistency
 * - Cost impact magnitude
 * - Business criticality assessment
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ConfidenceScore {

    // Overall confidence (0-100)
    private Double overallScore;
    private ConfidenceLevel level;

    // Individual factor scores (0-100 each)
    private Double dataQualityScore;         // Completeness and accuracy of metrics
    private Double patternConsistencyScore;   // Consistency of usage patterns
    private Double costImpactScore;          // Magnitude of cost savings
    private Double riskAssessmentScore;      // Risk evaluation confidence
    private Double businessImpactScore;      // Business criticality assessment

    // Supporting data
    private Integer daysOfHistoricalData;
    private Integer dataPointsAnalyzed;
    private Double patternVariability;       // Standard deviation in usage
    private String primaryFactorInfluence;   // Main factor affecting confidence

    // Explanation
    private String confidenceExplanation;
    private Map<String, Double> factorWeights;

    public enum ConfidenceLevel {
        VERY_HIGH,   // 85-100
        HIGH,        // 70-84
        MEDIUM,      // 55-69
        LOW,         // 40-54
        VERY_LOW     // 0-39
    }

    /**
     * Calculate overall confidence level from score
     */
    public static ConfidenceLevel calculateLevel(Double score) {
        if (score >= 85) return ConfidenceLevel.VERY_HIGH;
        if (score >= 70) return ConfidenceLevel.HIGH;
        if (score >= 55) return ConfidenceLevel.MEDIUM;
        if (score >= 40) return ConfidenceLevel.LOW;
        return ConfidenceLevel.VERY_LOW;
    }

    /**
     * Calculate weighted overall score
     */
    public static Double calculateOverallScore(
            Double dataQuality,
            Double patternConsistency,
            Double costImpact,
            Double riskAssessment,
            Double businessImpact
    ) {
        // Weighted average
        return (dataQuality * 0.25) +
               (patternConsistency * 0.25) +
               (costImpact * 0.20) +
               (riskAssessment * 0.20) +
               (businessImpact * 0.10);
    }
}
