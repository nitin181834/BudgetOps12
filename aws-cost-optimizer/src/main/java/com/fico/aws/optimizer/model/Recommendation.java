package com.fico.aws.optimizer.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Cost Optimization Recommendation
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Recommendation {

    private String recommendationId;
    private String resourceId;
    private ResourceType resourceType;
    private OptimizationType optimizationType;

    // ML-enhanced: Keep reference to analyzed resource for ML filtering
    private transient Resource resource;

    // Recommendation details
    private String title;
    private String description;
    private String actionRequired;
    private Priority priority;

    // Cost impact
    private Double monthlySavings;        // USD
    private Double annualSavings;         // USD
    private Double savingsPercentage;     // 0-100

    // Current vs Recommended
    private String currentConfiguration;
    private String recommendedConfiguration;
    private Map<String, Object> currentState;
    private Map<String, Object> recommendedState;

    // Confidence and risk
    private ConfidenceScore confidenceScore;
    private RiskLevel riskLevel;
    private List<String> riskFactors;

    // Implementation
    private ImplementationComplexity complexity;
    private Integer estimatedDurationMinutes;
    private Boolean requiresDowntime;
    private String rollbackProcedure;

    // Metadata
    private LocalDateTime generatedAt;
    private LocalDateTime expiresAt;
    private RecommendationStatus status;
    private String generatedBy;            // AI model version
    private Map<String, Object> metadata;

    public enum ResourceType {
        EC2_INSTANCE,
        RDS_INSTANCE,
        EBS_VOLUME,
        S3_BUCKET,
        DYNAMODB_TABLE,
        ELB,
        LAMBDA_FUNCTION
    }

    public enum OptimizationType {
        RIGHTSIZING,                      // Change instance type
        TERMINATE_IDLE,                   // Remove unused resources
        STOP_UNDERUTILIZED,              // Stop instances
        SNAPSHOT_AND_DELETE,             // Backup and remove
        STORAGE_CLASS_OPTIMIZATION,      // Change S3 storage class
        RESERVED_INSTANCE,               // Purchase RI
        SPOT_INSTANCE_CONVERSION,        // Convert to spot
        AUTO_SCALING_ADJUSTMENT,         // Modify scaling policy
        CAPACITY_OPTIMIZATION,           // Adjust provisioned capacity
        LIFECYCLE_POLICY                 // Add lifecycle rules
    }

    public enum Priority {
        CRITICAL,    // Immediate action recommended
        HIGH,        // High savings potential
        MEDIUM,      // Moderate savings
        LOW          // Minor optimization
    }

    public enum RiskLevel {
        VERY_LOW,    // 0-20% risk
        LOW,         // 21-40% risk
        MEDIUM,      // 41-60% risk
        HIGH,        // 61-80% risk
        VERY_HIGH    // 81-100% risk
    }

    public enum ImplementationComplexity {
        SIMPLE,      // One-click action
        MODERATE,    // Few manual steps
        COMPLEX,     // Multiple dependencies
        VERY_COMPLEX // Requires planning
    }

    public enum RecommendationStatus {
        ACTIVE,
        PENDING_APPROVAL,
        APPROVED,
        REJECTED,
        IN_PROGRESS,
        COMPLETED,
        FAILED,
        EXPIRED
    }
}
