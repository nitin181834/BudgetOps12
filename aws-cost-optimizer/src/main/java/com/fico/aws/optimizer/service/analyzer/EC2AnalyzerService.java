package com.fico.aws.optimizer.service.analyzer;

import com.fico.aws.optimizer.model.Resource;
import com.fico.aws.optimizer.service.AwsClientFactory;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.services.cloudwatch.CloudWatchClient;
import software.amazon.awssdk.services.cloudwatch.model.*;
import software.amazon.awssdk.services.ec2.Ec2Client;
import software.amazon.awssdk.services.ec2.model.*;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

/**
 * EC2 Instance Analyzer Service
 *
 * Analyzes EC2 instances for:
 * - CPU and memory utilization
 * - Idle instances (low activity)
 * - Rightsizing opportunities
 * - Cost optimization potential
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class EC2AnalyzerService {

    private final AwsClientFactory awsClientFactory;

    @Value("${aws.analysis.lookback-days:30}")
    private Integer lookbackDays;

    @Value("${aws.region:us-east-1}")
    private String awsRegion;

    // Thresholds
    private static final double IDLE_CPU_THRESHOLD = 5.0;
    private static final double UNDERUTILIZED_CPU_THRESHOLD = 20.0;
    private static final double OVERPROVISIONED_CPU_THRESHOLD = 70.0;

    /**
     * Analyze all EC2 instances in the account using the specified profile and region
     *
     * @param profile AWS CLI profile name
     * @param region AWS region
     */
    public List<Resource> analyzeAllInstances(String profile, String region) {
        log.info("Starting EC2 instance analysis with profile: {}, region: {}", profile, region);

        try {
            // Get profile-specific clients
            Ec2Client ec2Client = awsClientFactory.getEc2Client(profile, region);
            CloudWatchClient cloudWatchClient = awsClientFactory.getCloudWatchClient(profile, region);

            DescribeInstancesRequest request = DescribeInstancesRequest.builder().build();
            DescribeInstancesResponse response = ec2Client.describeInstances(request);

            List<Resource> resources = new ArrayList<>();
            int instanceLimit = 20;
            int analyzedCount = 0;
            boolean limitReached = false;

            outerLoop:
            for (Reservation reservation : response.reservations()) {
                for (Instance instance : reservation.instances()) {
                    // Skip terminated instances
                    if (instance.state().name() == InstanceStateName.TERMINATED) {
                        continue;
                    }

                    // Stop analyzing after reaching the limit
                    if (analyzedCount >= instanceLimit) {
                        limitReached = true;
                        break outerLoop;
                    }

                    Resource resource = analyzeInstance(instance, cloudWatchClient, region);
                    resources.add(resource);
                    analyzedCount++;
                }
            }

            if (limitReached) {
                log.info("Limited analysis to first {} instances for performance optimization in profile: {}, region: {}", instanceLimit, profile, region);
            } else {
                log.info("Analyzed {} EC2 instances in profile: {}, region: {}", resources.size(), profile, region);
            }

            return resources;

        } catch (Exception e) {
            log.error("Error analyzing EC2 instances with profile: {}, region: {}: {}", profile, region, e.getMessage(), e);
            return Collections.emptyList();
        }
    }

    /**
     * Analyze a single EC2 instance (ML-enhanced)
     */
    @SuppressWarnings("unchecked")
    private Resource analyzeInstance(Instance instance, CloudWatchClient cloudWatchClient, String region) {
        log.debug("Analyzing EC2 instance: {}", instance.instanceId());

        // Get CloudWatch metrics with time-series data
        Map<String, Object> metricsData = getCloudWatchMetrics(instance.instanceId(), cloudWatchClient);

        // Determine resource state
        Resource.ResourceState resourceState = convertInstanceState(instance.state().name());

        // Extract tags
        Map<String, String> tags = instance.tags().stream()
                .collect(Collectors.toMap(software.amazon.awssdk.services.ec2.model.Tag::key,
                                         software.amazon.awssdk.services.ec2.model.Tag::value));

        // Calculate monthly cost (simplified)
        Double monthlyCost = estimateMonthlyCost(instance.instanceType().toString(), resourceState);

        // Build resource with time-series data
        Resource resource = Resource.builder()
                .resourceId(instance.instanceId())
                .resourceArn(String.format("arn:aws:ec2:%s:*:instance/%s", region, instance.instanceId()))
                .resourceType(Resource.ResourceType.EC2_INSTANCE)
                .name(getInstanceName(tags))
                .region(region)
                .state(resourceState)
                .instanceType(instance.instanceType().toString())
                .cpuUtilization((Double) metricsData.get("CPUUtilization"))
                .networkIn((Double) metricsData.get("NetworkIn"))
                .networkOut((Double) metricsData.get("NetworkOut"))
                .monthlyCost(monthlyCost)
                .annualCost(monthlyCost * 12)
                .createdAt(LocalDateTime.ofInstant(instance.launchTime(), ZoneId.systemDefault()))
                .analyzedAt(LocalDateTime.now())
                .tags(tags)
                // ML-enhanced: Time-series data
                .cpuTimeSeries((List<Double>) metricsData.get("cpuTimeSeries"))
                .networkInTimeSeries((List<Double>) metricsData.get("networkInTimeSeries"))
                .networkOutTimeSeries((List<Double>) metricsData.get("networkOutTimeSeries"))
                .metricsStartTime((Instant) metricsData.get("metricsStartTime"))
                .metricsEndTime((Instant) metricsData.get("metricsEndTime"))
                .build();

        // Determine risk indicators
        resource.setIsIdle(resource.getCpuUtilization() != null && resource.getCpuUtilization() < IDLE_CPU_THRESHOLD);
        resource.setIsUnderutilized(resource.getCpuUtilization() != null && resource.getCpuUtilization() < UNDERUTILIZED_CPU_THRESHOLD);
        resource.setIsOverprovisioned(resource.getCpuUtilization() != null && resource.getCpuUtilization() < OVERPROVISIONED_CPU_THRESHOLD);

        return resource;
    }

    /**
     * Get CloudWatch metrics for an instance (ML-enhanced with time-series)
     */
    private Map<String, Object> getCloudWatchMetrics(String instanceId, CloudWatchClient cloudWatchClient) {
        Map<String, Object> result = new HashMap<>();

        Instant endTime = Instant.now();
        Instant startTime = endTime.minus(lookbackDays, ChronoUnit.DAYS);

        try {
            // CPU Utilization - Get time-series data
            var cpuData = getMetricTimeSeries("CPUUtilization", instanceId, startTime, endTime, cloudWatchClient);
            result.put("cpuTimeSeries", cpuData);
            result.put("CPUUtilization", calculateAverage(cpuData));

            // Network In - Get time-series data
            var networkInData = getMetricTimeSeries("NetworkIn", instanceId, startTime, endTime, cloudWatchClient);
            result.put("networkInTimeSeries", networkInData);
            result.put("NetworkIn", calculateSum(networkInData));

            // Network Out - Get time-series data
            var networkOutData = getMetricTimeSeries("NetworkOut", instanceId, startTime, endTime, cloudWatchClient);
            result.put("networkOutTimeSeries", networkOutData);
            result.put("NetworkOut", calculateSum(networkOutData));

            // Store time range
            result.put("metricsStartTime", startTime);
            result.put("metricsEndTime", endTime);

        } catch (Exception e) {
            log.warn("Error fetching CloudWatch metrics for instance {}: {}", instanceId, e.getMessage());
            // Return default values
            result.put("CPUUtilization", 0.0);
            result.put("NetworkIn", 0.0);
            result.put("NetworkOut", 0.0);
            result.put("cpuTimeSeries", new ArrayList<Double>());
            result.put("networkInTimeSeries", new ArrayList<Double>());
            result.put("networkOutTimeSeries", new ArrayList<Double>());
        }

        return result;
    }

    /**
     * Get time-series metric data from CloudWatch
     */
    private List<Double> getMetricTimeSeries(String metricName, String instanceId,
                                             Instant startTime, Instant endTime,
                                             CloudWatchClient cloudWatchClient) {
        List<Double> timeSeries = new ArrayList<>();

        try {
            GetMetricStatisticsRequest request = GetMetricStatisticsRequest.builder()
                    .namespace("AWS/EC2")
                    .metricName(metricName)
                    .dimensions(Dimension.builder()
                            .name("InstanceId")
                            .value(instanceId)
                            .build())
                    .startTime(startTime)
                    .endTime(endTime)
                    .period(3600) // 1 hour intervals
                    .statistics(Statistic.AVERAGE)
                    .build();

            GetMetricStatisticsResponse response = cloudWatchClient.getMetricStatistics(request);

            // Sort datapoints by timestamp and extract values
            timeSeries = response.datapoints().stream()
                    .sorted(Comparator.comparing(Datapoint::timestamp))
                    .map(Datapoint::average)
                    .collect(Collectors.toList());

            log.debug("Collected {} time-series data points for {} on instance {}",
                    timeSeries.size(), metricName, instanceId);

        } catch (Exception e) {
            log.debug("Could not fetch time-series for metric {} on instance {}: {}",
                    metricName, instanceId, e.getMessage());
        }

        return timeSeries;
    }

    /**
     * Calculate average from time-series
     */
    private Double calculateAverage(List<Double> timeSeries) {
        if (timeSeries == null || timeSeries.isEmpty()) {
            return 0.0;
        }
        return timeSeries.stream()
                .mapToDouble(Double::doubleValue)
                .average()
                .orElse(0.0);
    }

    /**
     * Calculate sum from time-series
     */
    private Double calculateSum(List<Double> timeSeries) {
        if (timeSeries == null || timeSeries.isEmpty()) {
            return 0.0;
        }
        return timeSeries.stream()
                .mapToDouble(Double::doubleValue)
                .sum();
    }

    /**
     * Get average metric value from CloudWatch
     */
    private Double getMetricAverage(String metricName, String instanceId, Instant startTime, Instant endTime, CloudWatchClient cloudWatchClient) {
        try {
            GetMetricStatisticsRequest request = GetMetricStatisticsRequest.builder()
                    .namespace("AWS/EC2")
                    .metricName(metricName)
                    .dimensions(Dimension.builder()
                            .name("InstanceId")
                            .value(instanceId)
                            .build())
                    .startTime(startTime)
                    .endTime(endTime)
                    .period(3600) // 1 hour
                    .statistics(Statistic.AVERAGE)
                    .build();

            GetMetricStatisticsResponse response = cloudWatchClient.getMetricStatistics(request);

            if (!response.datapoints().isEmpty()) {
                return response.datapoints().stream()
                        .mapToDouble(Datapoint::average)
                        .average()
                        .orElse(0.0);
            }
        } catch (Exception e) {
            log.debug("Could not fetch metric {} for instance {}: {}", metricName, instanceId, e.getMessage());
        }

        return 0.0;
    }

    /**
     * Get sum metric value from CloudWatch
     */
    private Double getMetricSum(String metricName, String instanceId, Instant startTime, Instant endTime, CloudWatchClient cloudWatchClient) {
        try {
            GetMetricStatisticsRequest request = GetMetricStatisticsRequest.builder()
                    .namespace("AWS/EC2")
                    .metricName(metricName)
                    .dimensions(Dimension.builder()
                            .name("InstanceId")
                            .value(instanceId)
                            .build())
                    .startTime(startTime)
                    .endTime(endTime)
                    .period(3600)
                    .statistics(Statistic.SUM)
                    .build();

            GetMetricStatisticsResponse response = cloudWatchClient.getMetricStatistics(request);

            if (!response.datapoints().isEmpty()) {
                return response.datapoints().stream()
                        .mapToDouble(Datapoint::sum)
                        .sum();
            }
        } catch (Exception e) {
            log.debug("Could not fetch metric {} for instance {}: {}", metricName, instanceId, e.getMessage());
        }

        return 0.0;
    }

    /**
     * Convert EC2 instance state to resource state
     */
    private Resource.ResourceState convertInstanceState(InstanceStateName state) {
        return switch (state) {
            case RUNNING -> Resource.ResourceState.RUNNING;
            case STOPPED -> Resource.ResourceState.STOPPED;
            case TERMINATED -> Resource.ResourceState.TERMINATED;
            case PENDING -> Resource.ResourceState.PENDING;
            default -> Resource.ResourceState.UNKNOWN;
        };
    }

    /**
     * Get instance name from tags
     */
    private String getInstanceName(Map<String, String> tags) {
        return tags.getOrDefault("Name", "Unnamed Instance");
    }

    /**
     * Estimate monthly cost (simplified pricing)
     */
    private Double estimateMonthlyCost(String instanceType, Resource.ResourceState state) {
        if (state == Resource.ResourceState.STOPPED || state == Resource.ResourceState.TERMINATED) {
            return 0.0;
        }

        // Simplified pricing (actual prices vary by region and instance type)
        Map<String, Double> hourlyPrices = Map.ofEntries(
                Map.entry("t3.nano", 0.0052),
                Map.entry("t3.micro", 0.0104),
                Map.entry("t3.small", 0.0208),
                Map.entry("t3.medium", 0.0416),
                Map.entry("t3.large", 0.0832),
                Map.entry("t3.xlarge", 0.1664),
                Map.entry("t3.2xlarge", 0.3328),
                Map.entry("m5.large", 0.096),
                Map.entry("m5.xlarge", 0.192),
                Map.entry("m5.2xlarge", 0.384),
                Map.entry("m5.4xlarge", 0.768),
                Map.entry("c5.large", 0.085),
                Map.entry("c5.xlarge", 0.17),
                Map.entry("r5.large", 0.126),
                Map.entry("r5.xlarge", 0.252)
        );

        double hourlyPrice = hourlyPrices.getOrDefault(instanceType, 0.10); // Default $0.10/hour
        return hourlyPrice * 730; // Hours per month
    }
}
