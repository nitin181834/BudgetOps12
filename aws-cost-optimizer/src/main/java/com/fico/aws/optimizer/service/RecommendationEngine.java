package com.fico.aws.optimizer.service;

import com.fico.aws.optimizer.model.ConfidenceScore;
import com.fico.aws.optimizer.model.Recommendation;
import com.fico.aws.optimizer.model.Resource;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Recommendation Engine with ML-based Pattern Detection
 *
 * Generates intelligent cost-optimization recommendations with confidence scoring
 * ML-Enhanced: Integrates time-series forecasting, anomaly detection, and ML-based confidence
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class RecommendationEngine {

    private final ConfidenceScorer confidenceScorer;
    private final com.fico.aws.optimizer.service.ml.MLModelService mlModelService;

    @Value("${optimizer.confidence.min-threshold:60.0}")
    private Double minConfidenceThreshold;

    @Value("${optimizer.cost.min-monthly-savings:10.0}")
    private Double minMonthlySavings;

    @Value("${ml.enabled:false}")
    private boolean mlEnabled;

    /**
     * Generate recommendations for a list of resources (ML-Enhanced)
     */
    public List<Recommendation> generateRecommendations(List<Resource> resources) {
        log.info("Generating recommendations for {} resources (ML enabled: {})",
                resources.size(), mlEnabled);

        // Step 1: ML enrichment - Add predictions to resources
        if (mlEnabled) {
            log.info("Enriching resources with ML predictions...");
            resources = resources.stream()
                    .map(mlModelService::enrichWithMLPredictions)
                    .collect(Collectors.toList());
        }

        // Step 2: Generate candidate recommendations
        List<Recommendation> candidates = new ArrayList<>();
        for (Resource resource : resources) {
            candidates.addAll(generateResourceRecommendations(resource));
        }

        // Step 3: ML-based filtering - Remove recommendations for anomalous resources
        if (mlEnabled) {
            int beforeAnomalyFilter = candidates.size();
            candidates = candidates.stream()
                    .filter(rec -> {
                        // Check if resource reference exists and is not anomalous
                        if (rec.getResource() != null) {
                            return !Boolean.TRUE.equals(rec.getResource().getIsAnomaly());
                        }
                        // If no resource reference, keep the recommendation
                        return true;
                    })
                    .collect(Collectors.toList());

            if (beforeAnomalyFilter > candidates.size()) {
                log.info("Filtered {} recommendations due to anomaly detection",
                        beforeAnomalyFilter - candidates.size());
            }
        }

        // Step 4: ML-based ranking
        if (mlEnabled) {
            candidates = mlModelService.rankRecommendations(candidates);
        }

        // Step 5: Filter by confidence threshold and minimum savings
        List<Recommendation> filteredRecommendations = candidates.stream()
                .filter(r -> r.getConfidenceScore().getOverallScore() >= minConfidenceThreshold)
                .filter(r -> r.getMonthlySavings() >= minMonthlySavings)
                .sorted(Comparator.comparing(Recommendation::getMonthlySavings).reversed())
                .collect(Collectors.toList());

        log.info("Generated {} recommendations (filtered from {} candidates)",
                filteredRecommendations.size(), candidates.size());

        return filteredRecommendations;
    }

    /**
     * Generate recommendations for a single resource
     */
    private List<Recommendation> generateResourceRecommendations(Resource resource) {
        List<Recommendation> recommendations = new ArrayList<>();

        // Validate resource has minimum required data
        if (!isValidResourceForRecommendation(resource)) {
            log.warn("Skipping recommendation generation for resource {} - incomplete data: type={}, cost={}, instanceType={}",
                    resource.getResourceId(),
                    resource.getResourceType(),
                    resource.getMonthlyCost(),
                    resource.getInstanceType());
            return recommendations;
        }

        switch (resource.getResourceType()) {
            case EC2_INSTANCE:
                recommendations.addAll(generateEC2Recommendations(resource));
                break;
            case RDS_INSTANCE:
                recommendations.addAll(generateRDSRecommendations(resource));
                break;
            case EBS_VOLUME:
                recommendations.addAll(generateEBSRecommendations(resource));
                break;
            case S3_BUCKET:
                recommendations.addAll(generateS3Recommendations(resource));
                break;
            case DYNAMODB_TABLE:
                recommendations.addAll(generateDynamoDBRecommendations(resource));
                break;
        }

        return recommendations;
    }

    /**
     * Validate resource has minimum required data for generating recommendations
     */
    private boolean isValidResourceForRecommendation(Resource resource) {
        if (resource == null) {
            return false;
        }

        // Check basic required fields
        if (resource.getResourceId() == null || resource.getResourceId().isEmpty()) {
            log.warn("Resource missing ID");
            return false;
        }

        if (resource.getResourceType() == null) {
            log.warn("Resource {} missing resource type", resource.getResourceId());
            return false;
        }

        // Check cost data (required for calculating savings)
        if (resource.getMonthlyCost() == null || resource.getMonthlyCost() <= 0) {
            log.debug("Resource {} has no cost data (monthlyCost={})",
                    resource.getResourceId(), resource.getMonthlyCost());
            return false;
        }

        // EC2 and RDS specific validation
        if (resource.getResourceType() == Resource.ResourceType.EC2_INSTANCE ||
            resource.getResourceType() == Resource.ResourceType.RDS_INSTANCE) {

            if (resource.getInstanceType() == null || resource.getInstanceType().isEmpty()) {
                log.warn("EC2/RDS resource {} missing instance type", resource.getResourceId());
                return false;
            }

            if (resource.getCpuUtilization() == null) {
                log.debug("Resource {} missing CPU utilization data", resource.getResourceId());
                return false;
            }
        }

        return true;
    }

    /**
     * Generate EC2-specific recommendations (ML-Enhanced)
     */
    private List<Recommendation> generateEC2Recommendations(Resource resource) {
        List<Recommendation> recommendations = new ArrayList<>();

        // ML-enhanced Rule 1: Terminate idle instances
        if (Boolean.TRUE.equals(resource.getIsIdle())) {
            // ML check: Don't terminate if spike predicted
            if (mlEnabled && resource.getPredictedPeakCpu() != null) {
                if (resource.getPredictedPeakCpu() > 20.0) {
                    log.info("Skipping idle termination for {} - ML predicts CPU spike to {}%",
                            resource.getResourceId(), resource.getPredictedPeakCpu());
                    // Skip this recommendation
                } else {
                    recommendations.add(createTerminateIdleRecommendation(resource));
                }
            } else {
                // No ML data, use traditional rule
                recommendations.add(createTerminateIdleRecommendation(resource));
            }
        }

        // ML-enhanced Rule 2: Rightsize underutilized instances
        if (Boolean.TRUE.equals(resource.getIsUnderutilized()) && !Boolean.TRUE.equals(resource.getIsIdle())) {
            Recommendation rightsizingRec = null;

            if (mlEnabled && Boolean.TRUE.equals(resource.getHasSeasonalPattern()) &&
                    resource.getPredictedPeakCpu() != null) {
                // Use ML-based rightsizing with predicted peak
                String recommendedType = determineInstanceTypeByPeak(
                        resource.getPredictedPeakCpu(),
                        resource.getInstanceType()
                );
                if (!recommendedType.equals(resource.getInstanceType())) {
                    rightsizingRec = createRightsizingRecommendation(resource, recommendedType);
                    log.debug("ML-based rightsizing for {}: predicted peak={}, recommended={}",
                            resource.getResourceId(), resource.getPredictedPeakCpu(), recommendedType);
                }
            } else {
                // Traditional rule-based rightsizing
                rightsizingRec = createRightsizingRecommendation(resource);
            }

            // Only add if we successfully created a recommendation
            if (rightsizingRec != null) {
                recommendations.add(rightsizingRec);
            }
        }

        // Rule 3: Stop instances during off-hours
        if (resource.getState() == Resource.ResourceState.RUNNING && !Boolean.TRUE.equals(resource.getIsIdle())) {
            recommendations.add(createStopDuringOffHoursRecommendation(resource));
        }

        return recommendations;
    }

    /**
     * Determine instance type based on predicted peak CPU (ML-enhanced)
     */
    private String determineInstanceTypeByPeak(Double predictedPeakCpu, String currentType) {
        // More conservative sizing when using ML predictions
        // Leave 20% headroom above predicted peak

        if (predictedPeakCpu < 40.0) {
            // Can downsize significantly
            return suggestSmallerInstanceType(currentType);
        } else if (predictedPeakCpu < 60.0) {
            // Modest downsize
            return currentType; // Keep same size for safety
        } else {
            // High predicted usage - don't downsize
            log.info("High predicted peak ({}%) - not downsizing {}", predictedPeakCpu, currentType);
            return currentType;
        }
    }

    /**
     * Create terminate idle instance recommendation
     */
    private Recommendation createTerminateIdleRecommendation(Resource resource) {
        Double monthlySavings = resource.getMonthlyCost();
        Double annualSavings = monthlySavings * 12;

        ConfidenceScore confidence = confidenceScorer.calculateConfidence(
                resource,
                90.0,  // High data quality for CPU metrics
                95.0,  // Very consistent idle pattern
                100.0, // Direct cost savings
                85.0,  // Low risk for idle resources
                70.0   // Medium business impact
        );

        return Recommendation.builder()
                .recommendationId(UUID.randomUUID().toString())
                .resourceId(resource.getResourceId())
                .resourceType(Recommendation.ResourceType.valueOf(resource.getResourceType().name()))
                .optimizationType(Recommendation.OptimizationType.TERMINATE_IDLE)
                .resource(resource)  // ML-enhanced: Add resource reference
                .title(String.format("Terminate idle EC2 instance: %s", resource.getName()))
                .description(String.format(
                        "Instance %s (%s) has been idle with CPU utilization below 5%% for the past %d days. " +
                        "This instance can be safely terminated to eliminate costs.",
                        resource.getName(), resource.getInstanceType(), 30
                ))
                .actionRequired("Terminate EC2 instance")
                .priority(Recommendation.Priority.HIGH)
                .monthlySavings(monthlySavings)
                .annualSavings(annualSavings)
                .savingsPercentage(100.0)
                .currentConfiguration(String.format("%s (Running, %.2f%% CPU)", resource.getInstanceType(), resource.getCpuUtilization()))
                .recommendedConfiguration("Terminated")
                .confidenceScore(confidence)
                .riskLevel(Recommendation.RiskLevel.VERY_LOW)
                .riskFactors(List.of("Instance has been idle for extended period", "No recent activity detected"))
                .complexity(Recommendation.ImplementationComplexity.SIMPLE)
                .estimatedDurationMinutes(5)
                .requiresDowntime(true)
                .rollbackProcedure("Launch new instance from AMI if needed")
                .generatedAt(LocalDateTime.now())
                .expiresAt(LocalDateTime.now().plusDays(7))
                .status(Recommendation.RecommendationStatus.ACTIVE)
                .generatedBy(mlEnabled ? "RecommendationEngine v2.0-ML" : "RecommendationEngine v1.0")
                .build();
    }

    /**
     * Create rightsizing recommendation (default - rule-based)
     */
    private Recommendation createRightsizingRecommendation(Resource resource) {
        String recommendedType = suggestSmallerInstanceType(resource.getInstanceType());

        // Don't create recommendation if we can't suggest a smaller type
        if (recommendedType.equals(resource.getInstanceType())) {
            log.info("Cannot rightsize {} - no smaller instance type available or unknown type: {}",
                    resource.getResourceId(), resource.getInstanceType());
            return null;
        }

        return createRightsizingRecommendation(resource, recommendedType);
    }

    /**
     * Create rightsizing recommendation with specific instance type (ML-enhanced)
     */
    private Recommendation createRightsizingRecommendation(Resource resource, String recommendedType) {
        Double newCost = estimateInstanceCost(recommendedType);
        Double monthlySavings = resource.getMonthlyCost() - newCost;
        Double annualSavings = monthlySavings * 12;
        Double savingsPercentage = (monthlySavings / resource.getMonthlyCost()) * 100;

        ConfidenceScore confidence = confidenceScorer.calculateConfidence(
                resource,
                85.0,  // Good data quality
                80.0,  // Consistent low utilization
                90.0,  // Significant cost savings
                75.0,  // Some risk in performance
                80.0   // Moderate business impact
        );

        String description;
        if (mlEnabled && resource.getPredictedPeakCpu() != null) {
            description = String.format(
                    "Instance %s (%s) is underutilized with average CPU of %.2f%%. " +
                    "ML predicts peak CPU of %.2f%% in next 7 days. " +
                    "Downsizing to %s would save $%.2f per month while maintaining adequate capacity for predicted peaks.",
                    resource.getName(), resource.getInstanceType(), resource.getCpuUtilization(),
                    resource.getPredictedPeakCpu(), recommendedType, monthlySavings
            );
        } else {
            description = String.format(
                    "Instance %s (%s) is underutilized with average CPU of %.2f%%. " +
                    "Downsizing to %s would save $%.2f per month while maintaining adequate capacity.",
                    resource.getName(), resource.getInstanceType(), resource.getCpuUtilization(),
                    recommendedType, monthlySavings
            );
        }

        return Recommendation.builder()
                .recommendationId(UUID.randomUUID().toString())
                .resourceId(resource.getResourceId())
                .resourceType(Recommendation.ResourceType.EC2_INSTANCE)
                .optimizationType(Recommendation.OptimizationType.RIGHTSIZING)
                .resource(resource)  // ML-enhanced: Add resource reference
                .title(String.format("Rightsize EC2 instance: %s", resource.getName()))
                .description(description)
                .actionRequired("Change instance type")
                .priority(monthlySavings > 50 ? Recommendation.Priority.HIGH : Recommendation.Priority.MEDIUM)
                .monthlySavings(monthlySavings)
                .annualSavings(annualSavings)
                .savingsPercentage(savingsPercentage)
                .currentConfiguration(resource.getInstanceType())
                .recommendedConfiguration(recommendedType)
                .confidenceScore(confidence)
                .riskLevel(Recommendation.RiskLevel.LOW)
                .riskFactors(List.of(
                        "Requires instance stop/start",
                        "Performance should be monitored post-change"
                ))
                .complexity(Recommendation.ImplementationComplexity.MODERATE)
                .estimatedDurationMinutes(15)
                .requiresDowntime(true)
                .rollbackProcedure("Change instance type back to original size")
                .generatedAt(LocalDateTime.now())
                .expiresAt(LocalDateTime.now().plusDays(7))
                .status(Recommendation.RecommendationStatus.ACTIVE)
                .generatedBy(mlEnabled ? "RecommendationEngine v2.0-ML" : "RecommendationEngine v1.0")
                .build();
    }

    /**
     * Create stop during off-hours recommendation
     */
    private Recommendation createStopDuringOffHoursRecommendation(Resource resource) {
        Double monthlySavings = resource.getMonthlyCost() * 0.50; // 50% savings (12 hours/day off)
        Double annualSavings = monthlySavings * 12;

        ConfidenceScore confidence = confidenceScorer.calculateConfidence(
                resource,
                80.0, 70.0, 85.0, 70.0, 60.0
        );

        return Recommendation.builder()
                .recommendationId(UUID.randomUUID().toString())
                .resourceId(resource.getResourceId())
                .resourceType(Recommendation.ResourceType.EC2_INSTANCE)
                .optimizationType(Recommendation.OptimizationType.STOP_UNDERUTILIZED)
                .resource(resource)  // ML-enhanced: Add resource reference
                .title(String.format("Schedule stop/start for: %s", resource.getName()))
                .description("Implement automated stop/start schedule to run only during business hours")
                .actionRequired("Create stop/start schedule")
                .priority(Recommendation.Priority.MEDIUM)
                .monthlySavings(monthlySavings)
                .annualSavings(annualSavings)
                .savingsPercentage(50.0)
                .currentConfiguration("Always running")
                .recommendedConfiguration("Run during business hours only (12h/day)")
                .confidenceScore(confidence)
                .riskLevel(Recommendation.RiskLevel.LOW)
                .riskFactors(List.of("Requires schedule automation"))
                .complexity(Recommendation.ImplementationComplexity.MODERATE)
                .estimatedDurationMinutes(20)
                .requiresDowntime(false)
                .rollbackProcedure("Remove schedule and start instance")
                .generatedAt(LocalDateTime.now())
                .expiresAt(LocalDateTime.now().plusDays(7))
                .status(Recommendation.RecommendationStatus.ACTIVE)
                .generatedBy(mlEnabled ? "RecommendationEngine v2.0-ML" : "RecommendationEngine v1.0")
                .build();
    }

    // Similar methods for RDS, EBS, S3, DynamoDB...
    /**
     * Generate RDS-specific recommendations
     */
    private List<Recommendation> generateRDSRecommendations(Resource resource) {
        List<Recommendation> recommendations = new ArrayList<>();

        // Rule 1: Rightsize underutilized RDS instances
        if (Boolean.TRUE.equals(resource.getIsUnderutilized()) && resource.getCpuUtilization() != null) {
            if (resource.getCpuUtilization() < 20.0) {
                // Similar to EC2 rightsizing
                String currentType = resource.getInstanceType();
                String recommendedType = suggestSmallerInstanceType(currentType);

                if (!recommendedType.equals(currentType)) {
                    Double newCost = estimateInstanceCost(recommendedType);
                    Double savings = resource.getMonthlyCost() - newCost;

                    recommendations.add(createRDSRecommendation(
                            resource,
                            Recommendation.OptimizationType.RIGHTSIZING,
                            "Rightsize underutilized RDS instance",
                            String.format("RDS instance %s (%s) is underutilized with %.2f%% CPU. Downsize to %s to save costs.",
                                    resource.getName(), currentType, resource.getCpuUtilization(), recommendedType),
                            recommendedType,
                            savings,
                            Recommendation.Priority.HIGH,
                            Recommendation.RiskLevel.LOW,
                            true // requires downtime
                    ));
                }
            }
        }

        // Rule 2: Stop non-production RDS during off-hours
        if (resource.getState() == Resource.ResourceState.RUNNING &&
                (resource.getTags() != null && !resource.getTags().getOrDefault("Environment", "").equalsIgnoreCase("production"))) {
            Double savings = resource.getMonthlyCost() * 0.50; // 50% savings for 12-hour stop

            recommendations.add(createRDSRecommendation(
                    resource,
                    Recommendation.OptimizationType.STOP_UNDERUTILIZED,
                    "Schedule stop/start for non-production RDS",
                    String.format("Non-production RDS instance %s can be stopped during off-hours to save costs.", resource.getName()),
                    "Automated stop/start schedule",
                    savings,
                    Recommendation.Priority.MEDIUM,
                    Recommendation.RiskLevel.LOW,
                    false
            ));
        }

        // Rule 3: Convert to Reserved Instances (if consistent usage)
        if (resource.getState() == Resource.ResourceState.RUNNING) {
            Double riSavings = resource.getMonthlyCost() * 0.40; // ~40% RI savings

            recommendations.add(createRDSRecommendation(
                    resource,
                    Recommendation.OptimizationType.RESERVED_INSTANCE,
                    "Purchase RDS Reserved Instance",
                    String.format("RDS instance %s runs consistently. Purchase 1-year RI for 40%% cost savings.", resource.getName()),
                    "1-year Reserved Instance",
                    riSavings,
                    Recommendation.Priority.MEDIUM,
                    Recommendation.RiskLevel.VERY_LOW,
                    false
            ));
        }

        // Rule 4: Optimize storage type (gp2 to gp3)
        if (resource.getStorageType() != null && resource.getStorageType().equals("gp2")) {
            Double storageSavings = resource.getMonthlyCost() * 0.20; // ~20% cheaper

            recommendations.add(createRDSRecommendation(
                    resource,
                    Recommendation.OptimizationType.STORAGE_CLASS_OPTIMIZATION,
                    "Migrate RDS storage from gp2 to gp3",
                    "RDS storage can be migrated from gp2 to gp3 for 20% cost savings with same performance.",
                    "gp3 storage",
                    storageSavings,
                    Recommendation.Priority.LOW,
                    Recommendation.RiskLevel.VERY_LOW,
                    false
            ));
        }

        return recommendations;
    }

    /**
     * Generate EBS-specific recommendations
     */
    private List<Recommendation> generateEBSRecommendations(Resource resource) {
        List<Recommendation> recommendations = new ArrayList<>();

        // Rule 1: Delete unattached/orphaned volumes
        if (Boolean.TRUE.equals(resource.getIsOrphaned()) ||
                resource.getState() == Resource.ResourceState.AVAILABLE) {

            recommendations.add(createEBSRecommendation(
                    resource,
                    Recommendation.OptimizationType.SNAPSHOT_AND_DELETE,
                    "Delete unattached EBS volume",
                    String.format("EBS volume %s (%s GB) is not attached to any instance. Create snapshot and delete to eliminate costs.",
                            resource.getName(),
                            resource.getVolumeSize() != null ? resource.getVolumeSize() : "?"),
                    "Snapshot + Delete",
                    resource.getMonthlyCost(),
                    Recommendation.Priority.HIGH,
                    Recommendation.RiskLevel.VERY_LOW
            ));
        }

        // Rule 2: Migrate gp2 to gp3 (20% cheaper, better performance)
        if (resource.getVolumeType() != null && resource.getVolumeType().equals("gp2") &&
                resource.getState() == Resource.ResourceState.IN_USE) {

            Double savings = resource.getMonthlyCost() * 0.20; // gp3 is ~20% cheaper

            recommendations.add(createEBSRecommendation(
                    resource,
                    Recommendation.OptimizationType.STORAGE_CLASS_OPTIMIZATION,
                    "Migrate EBS volume from gp2 to gp3",
                    String.format("Volume %s uses gp2. Migrate to gp3 for 20%% cost savings with better baseline performance.",
                            resource.getName()),
                    "gp3",
                    savings,
                    Recommendation.Priority.MEDIUM,
                    Recommendation.RiskLevel.VERY_LOW
            ));
        }

        // Rule 3: Reduce over-provisioned IOPS
        if (resource.getIops() != null && resource.getIops() > 3000 &&
                resource.getVolumeType() != null && resource.getVolumeType().startsWith("io")) {

            // Provisioned IOPS volumes are expensive
            Double savings = resource.getMonthlyCost() * 0.30;

            recommendations.add(createEBSRecommendation(
                    resource,
                    Recommendation.OptimizationType.CAPACITY_OPTIMIZATION,
                    "Reduce over-provisioned IOPS",
                    String.format("Volume %s has %d provisioned IOPS. Consider reducing if not fully utilized.",
                            resource.getName(), resource.getIops()),
                    "Optimized IOPS",
                    savings,
                    Recommendation.Priority.MEDIUM,
                    Recommendation.RiskLevel.LOW
            ));
        }

        // Rule 4: Delete old snapshots (if age data available)
        if (Boolean.TRUE.equals(resource.getIsSnapshot()) && resource.getAge() != null && resource.getAge() > 90) {
            recommendations.add(createEBSRecommendation(
                    resource,
                    Recommendation.OptimizationType.LIFECYCLE_POLICY,
                    "Delete old EBS snapshot",
                    String.format("Snapshot %s is %d days old and may no longer be needed. Review and delete if unnecessary.",
                            resource.getName(), resource.getAge()),
                    "Deleted",
                    resource.getMonthlyCost(),
                    Recommendation.Priority.LOW,
                    Recommendation.RiskLevel.MEDIUM
            ));
        }

        return recommendations;
    }

    /**
     * Generate S3-specific recommendations
     */
    private List<Recommendation> generateS3Recommendations(Resource resource) {
        List<Recommendation> recommendations = new ArrayList<>();

        // Rule 1: Enable Intelligent-Tiering (automatic cost optimization)
        if (resource.getStorageClass() != null && resource.getStorageClass().equals("STANDARD")) {
            Double savings = resource.getMonthlyCost() * 0.40; // ~40% average savings

            recommendations.add(createS3Recommendation(
                    resource,
                    Recommendation.OptimizationType.STORAGE_CLASS_OPTIMIZATION,
                    "Enable S3 Intelligent-Tiering",
                    String.format("Bucket %s uses Standard storage. Enable Intelligent-Tiering to automatically move objects to cost-effective tiers.",
                            resource.getName()),
                    "INTELLIGENT_TIERING",
                    savings,
                    Recommendation.Priority.HIGH,
                    Recommendation.RiskLevel.VERY_LOW
            ));
        }

        // Rule 2: Move infrequent access data to S3-IA or Glacier
        if (resource.getLastAccessDays() != null && resource.getLastAccessDays() > 90) {
            Double savings = resource.getMonthlyCost() * 0.50; // 50% cheaper for IA

            String recommendedClass = resource.getLastAccessDays() > 180 ? "GLACIER" : "STANDARD_IA";
            Double glacierSavings = resource.getLastAccessDays() > 180 ? resource.getMonthlyCost() * 0.75 : savings;

            recommendations.add(createS3Recommendation(
                    resource,
                    Recommendation.OptimizationType.STORAGE_CLASS_OPTIMIZATION,
                    "Move infrequently accessed data to cheaper storage",
                    String.format("Bucket %s hasn't been accessed in %d days. Move to %s for significant savings.",
                            resource.getName(), resource.getLastAccessDays(), recommendedClass),
                    recommendedClass,
                    glacierSavings,
                    Recommendation.Priority.HIGH,
                    Recommendation.RiskLevel.LOW
            ));
        }

        // Rule 3: Implement lifecycle policies
        if (resource.getHasLifecyclePolicy() != null && !resource.getHasLifecyclePolicy()) {
            Double savings = resource.getMonthlyCost() * 0.30;

            recommendations.add(createS3Recommendation(
                    resource,
                    Recommendation.OptimizationType.LIFECYCLE_POLICY,
                    "Implement S3 lifecycle policy",
                    String.format("Bucket %s has no lifecycle policy. Automate transitions and deletions to optimize costs.",
                            resource.getName()),
                    "Lifecycle policy: Standard → IA (30d) → Glacier (90d) → Delete (365d)",
                    savings,
                    Recommendation.Priority.MEDIUM,
                    Recommendation.RiskLevel.LOW
            ));
        }

        // Rule 4: Delete incomplete multipart uploads
        if (resource.getIncompleteMultipartUploads() != null && resource.getIncompleteMultipartUploads() > 0) {
            Double savings = resource.getMonthlyCost() * 0.10; // Can be substantial

            recommendations.add(createS3Recommendation(
                    resource,
                    Recommendation.OptimizationType.LIFECYCLE_POLICY,
                    "Clean up incomplete multipart uploads",
                    String.format("Bucket %s has %d incomplete multipart uploads consuming storage. Add lifecycle rule to delete them.",
                            resource.getName(), resource.getIncompleteMultipartUploads()),
                    "Lifecycle: Delete incomplete uploads after 7 days",
                    savings,
                    Recommendation.Priority.LOW,
                    Recommendation.RiskLevel.VERY_LOW
            ));
        }

        // Rule 5: Enable versioning cleanup for old versions
        if (Boolean.TRUE.equals(resource.getVersioningEnabled()) &&
                resource.getOldVersionsCount() != null && resource.getOldVersionsCount() > 100) {

            Double versioningSavings = resource.getMonthlyCost() * 0.25;

            recommendations.add(createS3Recommendation(
                    resource,
                    Recommendation.OptimizationType.LIFECYCLE_POLICY,
                    "Clean up old object versions",
                    String.format("Bucket %s has %d old versions. Add lifecycle rule to delete versions older than 30 days.",
                            resource.getName(), resource.getOldVersionsCount()),
                    "Lifecycle: Delete old versions after 30 days",
                    versioningSavings,
                    Recommendation.Priority.MEDIUM,
                    Recommendation.RiskLevel.LOW
            ));
        }

        return recommendations;
    }

    /**
     * Generate DynamoDB-specific recommendations
     */
    private List<Recommendation> generateDynamoDBRecommendations(Resource resource) {
        List<Recommendation> recommendations = new ArrayList<>();

        // Rule 1: Convert underutilized provisioned tables to on-demand
        if (Boolean.TRUE.equals(resource.getIsUnderutilized())) {
            Double savings = resource.getMonthlyCost() * 0.30; // ~30% savings

            recommendations.add(createDynamoDBRecommendation(
                    resource,
                    Recommendation.OptimizationType.CAPACITY_OPTIMIZATION,
                    "Convert to on-demand pricing",
                    String.format("DynamoDB table %s is underutilized. Convert from provisioned to on-demand pricing to save costs.",
                            resource.getName()),
                    "On-Demand Pricing",
                    savings,
                    Recommendation.Priority.MEDIUM,
                    Recommendation.RiskLevel.VERY_LOW
            ));
        }

        // Rule 2: Enable auto-scaling for provisioned capacity
        if (!Boolean.TRUE.equals(resource.getIsUnderutilized())) {
            Double savings = resource.getMonthlyCost() * 0.20;

            recommendations.add(createDynamoDBRecommendation(
                    resource,
                    Recommendation.OptimizationType.AUTO_SCALING_ADJUSTMENT,
                    "Enable DynamoDB auto-scaling",
                    String.format("Table %s can benefit from auto-scaling to match workload demand and reduce costs.",
                            resource.getName()),
                    "Auto-Scaling (Min: 5, Max: 100)",
                    savings,
                    Recommendation.Priority.LOW,
                    Recommendation.RiskLevel.VERY_LOW
            ));
        }

        return recommendations;
    }

    /**
     * Create RDS-specific recommendation
     */
    private Recommendation createRDSRecommendation(Resource resource, Recommendation.OptimizationType type,
                                                   String title, String description, String recommendedConfig,
                                                   Double savings, Recommendation.Priority priority,
                                                   Recommendation.RiskLevel riskLevel, boolean requiresDowntime) {
        ConfidenceScore confidence = confidenceScorer.calculateConfidence(resource, 80.0, 75.0, 85.0, 75.0, 70.0);

        return Recommendation.builder()
                .recommendationId(UUID.randomUUID().toString())
                .resourceId(resource.getResourceId())
                .resourceType(Recommendation.ResourceType.RDS_INSTANCE)
                .optimizationType(type)
                .resource(resource)
                .title(title)
                .description(description)
                .actionRequired("Update RDS configuration")
                .priority(priority)
                .monthlySavings(savings)
                .annualSavings(savings * 12)
                .savingsPercentage((savings / resource.getMonthlyCost()) * 100)
                .currentConfiguration(resource.getInstanceType() != null ? resource.getInstanceType() : "Current")
                .recommendedConfiguration(recommendedConfig)
                .confidenceScore(confidence)
                .riskLevel(riskLevel)
                .complexity(Recommendation.ImplementationComplexity.MODERATE)
                .estimatedDurationMinutes(requiresDowntime ? 30 : 15)
                .requiresDowntime(requiresDowntime)
                .rollbackProcedure("Restore from snapshot or revert configuration")
                .generatedAt(LocalDateTime.now())
                .expiresAt(LocalDateTime.now().plusDays(7))
                .status(Recommendation.RecommendationStatus.ACTIVE)
                .generatedBy(mlEnabled ? "RecommendationEngine v2.0-ML" : "RecommendationEngine v1.0")
                .build();
    }

    /**
     * Create EBS-specific recommendation
     */
    private Recommendation createEBSRecommendation(Resource resource, Recommendation.OptimizationType type,
                                                   String title, String description, String recommendedConfig,
                                                   Double savings, Recommendation.Priority priority,
                                                   Recommendation.RiskLevel riskLevel) {
        ConfidenceScore confidence = confidenceScorer.calculateConfidence(resource, 85.0, 80.0, 90.0, 80.0, 70.0);

        return Recommendation.builder()
                .recommendationId(UUID.randomUUID().toString())
                .resourceId(resource.getResourceId())
                .resourceType(Recommendation.ResourceType.EBS_VOLUME)
                .optimizationType(type)
                .resource(resource)
                .title(title)
                .description(description)
                .actionRequired("Update EBS configuration")
                .priority(priority)
                .monthlySavings(savings)
                .annualSavings(savings * 12)
                .savingsPercentage((savings / resource.getMonthlyCost()) * 100)
                .currentConfiguration(resource.getVolumeType() != null ? resource.getVolumeType() : "Current")
                .recommendedConfiguration(recommendedConfig)
                .confidenceScore(confidence)
                .riskLevel(riskLevel)
                .complexity(Recommendation.ImplementationComplexity.SIMPLE)
                .estimatedDurationMinutes(10)
                .requiresDowntime(false)
                .rollbackProcedure("Restore from snapshot if needed")
                .generatedAt(LocalDateTime.now())
                .expiresAt(LocalDateTime.now().plusDays(7))
                .status(Recommendation.RecommendationStatus.ACTIVE)
                .generatedBy(mlEnabled ? "RecommendationEngine v2.0-ML" : "RecommendationEngine v1.0")
                .build();
    }

    /**
     * Create S3-specific recommendation
     */
    private Recommendation createS3Recommendation(Resource resource, Recommendation.OptimizationType type,
                                                  String title, String description, String recommendedConfig,
                                                  Double savings, Recommendation.Priority priority,
                                                  Recommendation.RiskLevel riskLevel) {
        ConfidenceScore confidence = confidenceScorer.calculateConfidence(resource, 80.0, 85.0, 85.0, 85.0, 75.0);

        return Recommendation.builder()
                .recommendationId(UUID.randomUUID().toString())
                .resourceId(resource.getResourceId())
                .resourceType(Recommendation.ResourceType.S3_BUCKET)
                .optimizationType(type)
                .resource(resource)
                .title(title)
                .description(description)
                .actionRequired("Update S3 bucket configuration")
                .priority(priority)
                .monthlySavings(savings)
                .annualSavings(savings * 12)
                .savingsPercentage((savings / resource.getMonthlyCost()) * 100)
                .currentConfiguration(resource.getStorageClass() != null ? resource.getStorageClass() : "STANDARD")
                .recommendedConfiguration(recommendedConfig)
                .confidenceScore(confidence)
                .riskLevel(riskLevel)
                .complexity(Recommendation.ImplementationComplexity.SIMPLE)
                .estimatedDurationMinutes(10)
                .requiresDowntime(false)
                .rollbackProcedure("Revert storage class or lifecycle policy")
                .generatedAt(LocalDateTime.now())
                .expiresAt(LocalDateTime.now().plusDays(7))
                .status(Recommendation.RecommendationStatus.ACTIVE)
                .generatedBy(mlEnabled ? "RecommendationEngine v2.0-ML" : "RecommendationEngine v1.0")
                .build();
    }

    /**
     * Create DynamoDB-specific recommendation
     */
    private Recommendation createDynamoDBRecommendation(Resource resource, Recommendation.OptimizationType type,
                                                        String title, String description, String recommendedConfig,
                                                        Double savings, Recommendation.Priority priority,
                                                        Recommendation.RiskLevel riskLevel) {
        ConfidenceScore confidence = confidenceScorer.calculateConfidence(resource, 75.0, 75.0, 80.0, 85.0, 70.0);

        return Recommendation.builder()
                .recommendationId(UUID.randomUUID().toString())
                .resourceId(resource.getResourceId())
                .resourceType(Recommendation.ResourceType.DYNAMODB_TABLE)
                .optimizationType(type)
                .resource(resource)
                .title(title)
                .description(description)
                .actionRequired("Update DynamoDB table configuration")
                .priority(priority)
                .monthlySavings(savings)
                .annualSavings(savings * 12)
                .savingsPercentage((savings / resource.getMonthlyCost()) * 100)
                .currentConfiguration("Provisioned Capacity")
                .recommendedConfiguration(recommendedConfig)
                .confidenceScore(confidence)
                .riskLevel(riskLevel)
                .complexity(Recommendation.ImplementationComplexity.SIMPLE)
                .estimatedDurationMinutes(5)
                .requiresDowntime(false)
                .rollbackProcedure("Revert to provisioned capacity")
                .generatedAt(LocalDateTime.now())
                .expiresAt(LocalDateTime.now().plusDays(7))
                .status(Recommendation.RecommendationStatus.ACTIVE)
                .generatedBy(mlEnabled ? "RecommendationEngine v2.0-ML" : "RecommendationEngine v1.0")
                .build();
    }

    private String suggestSmallerInstanceType(String currentType) {
        Map<String, String> downsizeMap = Map.ofEntries(
                // T3 family
                Map.entry("t3.2xlarge", "t3.xlarge"),
                Map.entry("t3.xlarge", "t3.large"),
                Map.entry("t3.large", "t3.medium"),
                Map.entry("t3.medium", "t3.small"),
                // M5 family (general purpose)
                Map.entry("m5.24xlarge", "m5.12xlarge"),
                Map.entry("m5.12xlarge", "m5.8xlarge"),
                Map.entry("m5.8xlarge", "m5.4xlarge"),
                Map.entry("m5.4xlarge", "m5.2xlarge"),
                Map.entry("m5.2xlarge", "m5.xlarge"),
                Map.entry("m5.xlarge", "m5.large"),
                Map.entry("m5.large", "m5.medium"),
                // C5 family (compute optimized)
                Map.entry("c5.9xlarge", "c5.4xlarge"),
                Map.entry("c5.4xlarge", "c5.2xlarge"),
                Map.entry("c5.2xlarge", "c5.xlarge"),
                Map.entry("c5.xlarge", "c5.large"),
                Map.entry("c5.large", "c5.medium"),
                // R5 family (memory optimized)
                Map.entry("r5.12xlarge", "r5.8xlarge"),
                Map.entry("r5.8xlarge", "r5.4xlarge"),
                Map.entry("r5.4xlarge", "r5.2xlarge"),
                Map.entry("r5.2xlarge", "r5.xlarge"),
                Map.entry("r5.xlarge", "r5.large"),
                Map.entry("r5.large", "r5.medium")
        );

        String suggested = downsizeMap.get(currentType);

        if (suggested == null) {
            log.warn("No downsize mapping found for instance type: {}. Consider adding it to the downsize map.", currentType);
            return currentType;
        }

        return suggested;
    }

    private Double estimateInstanceCost(String instanceType) {
        // Monthly costs in USD (approximate, US-East-1 pricing)
        Map<String, Double> monthlyCosts = Map.ofEntries(
                // T3 family
                Map.entry("t3.small", 15.18),
                Map.entry("t3.medium", 30.37),
                Map.entry("t3.large", 60.74),
                Map.entry("t3.xlarge", 121.47),
                Map.entry("t3.2xlarge", 242.93),
                // M5 family
                Map.entry("m5.medium", 70.08),
                Map.entry("m5.large", 140.16),
                Map.entry("m5.xlarge", 280.32),
                Map.entry("m5.2xlarge", 560.64),
                Map.entry("m5.4xlarge", 1121.28),
                Map.entry("m5.8xlarge", 2242.56),
                Map.entry("m5.12xlarge", 3363.84),
                Map.entry("m5.16xlarge", 4485.12),
                Map.entry("m5.24xlarge", 6727.68),
                // C5 family
                Map.entry("c5.medium", 62.05),
                Map.entry("c5.large", 124.10),
                Map.entry("c5.xlarge", 248.20),
                Map.entry("c5.2xlarge", 496.40),
                Map.entry("c5.4xlarge", 992.80),
                Map.entry("c5.9xlarge", 2233.80),
                // R5 family
                Map.entry("r5.medium", 91.98),
                Map.entry("r5.large", 183.96),
                Map.entry("r5.xlarge", 367.92),
                Map.entry("r5.2xlarge", 735.84),
                Map.entry("r5.4xlarge", 1471.68),
                Map.entry("r5.8xlarge", 2943.36),
                Map.entry("r5.12xlarge", 4415.04)
        );

        Double cost = monthlyCosts.get(instanceType);

        if (cost == null) {
            log.warn("No pricing found for instance type: {}. Using fallback estimate.", instanceType);
            // Fallback: estimate based on naming pattern
            return 100.0; // Conservative fallback
        }

        return cost;
    }
}
