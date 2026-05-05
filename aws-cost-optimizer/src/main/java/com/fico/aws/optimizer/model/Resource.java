package com.fico.aws.optimizer.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Base AWS Resource Model
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Resource {

    private String resourceId;
    private String resourceArn;
    private ResourceType resourceType;
    private String name;
    private String region;
    private ResourceState state;

    // Metrics
    private Double cpuUtilization;        // Percentage (0-100)
    private Double memoryUtilization;     // Percentage (0-100)
    private Double networkIn;             // Bytes
    private Double networkOut;            // Bytes
    private Double storageUsed;           // GB
    private Double storageTotal;          // GB

    // Cost information
    private Double monthlyCost;           // USD
    private Double annualCost;            // USD
    private String instanceType;          // e.g., t3.medium, db.t3.small

    // Timestamps
    private LocalDateTime createdAt;
    private LocalDateTime lastAccessedAt;
    private LocalDateTime analyzedAt;

    // Metadata
    private Map<String, String> tags;
    private Map<String, Object> additionalMetrics;

    // Risk indicators
    private Boolean isIdle;               // No activity for configured period
    private Boolean isUnderutilized;      // Below utilization threshold
    private Boolean isOverprovisioned;    // Capacity exceeds usage
    private Boolean hasNoSnapshots;       // Missing backup
    private Boolean isOrphaned;           // Not attached to any resource

    // Service-specific fields
    // RDS specific
    private String storageType;           // gp2, gp3, io1, io2, etc.
    private String engine;                // mysql, postgres, etc.
    private String engineVersion;

    // EBS specific
    private String volumeType;            // gp2, gp3, io1, io2, st1, sc1
    private Integer volumeSize;           // GB
    private Integer iops;                 // Provisioned IOPS
    private String attachmentState;       // attached, detached
    private Boolean isSnapshot;           // Is this a snapshot?
    private Integer age;                  // Age in days

    // S3 specific
    private String storageClass;          // STANDARD, STANDARD_IA, GLACIER, etc.
    private Integer lastAccessDays;       // Days since last access
    private Boolean hasLifecyclePolicy;   // Has lifecycle rules configured
    private Boolean versioningEnabled;    // Versioning enabled
    private Integer oldVersionsCount;     // Number of old versions
    private Integer incompleteMultipartUploads; // Count of incomplete uploads
    private Long bucketSizeBytes;         // Total bucket size in bytes

    // ML-enhanced: Time-series data (30 days × 24 hours = 720 data points)
    private List<Double> cpuTimeSeries;         // Hourly CPU utilization percentages
    private List<Double> networkInTimeSeries;   // Hourly network in (bytes)
    private List<Double> networkOutTimeSeries;  // Hourly network out (bytes)
    private Instant metricsStartTime;           // Start time of metrics collection
    private Instant metricsEndTime;             // End time of metrics collection

    // ML-derived features
    private Map<String, Double> mlFeatures;     // e.g., {"weekly_variance": 0.42, "trend_slope": 1.5}
    private Map<String, Object> mlPredictions;  // Model outputs and predictions

    // ML-based flags and predictions
    private Boolean hasSeasonalPattern;         // Weekly or daily seasonal pattern detected
    private Boolean isAnomaly;                  // Unusual behavior detected by ML
    private Double predictedPeakCpu;            // Predicted peak CPU in next 7 days (%)
    private Double mlConfidenceScore;           // ML-adjusted confidence score (0-100)

    public enum ResourceType {
        EC2_INSTANCE,
        RDS_INSTANCE,
        EBS_VOLUME,
        S3_BUCKET,
        DYNAMODB_TABLE,
        ELB,
        LAMBDA_FUNCTION
    }

    public enum ResourceState {
        RUNNING,
        STOPPED,
        TERMINATED,
        AVAILABLE,
        IN_USE,
        PENDING,
        UNKNOWN
    }
}
