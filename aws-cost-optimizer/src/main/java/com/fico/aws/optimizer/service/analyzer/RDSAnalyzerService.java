package com.fico.aws.optimizer.service.analyzer;

import com.fico.aws.optimizer.model.Resource;
import com.fico.aws.optimizer.service.AwsClientFactory;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.services.cloudwatch.CloudWatchClient;
import software.amazon.awssdk.services.cloudwatch.model.*;
import software.amazon.awssdk.services.rds.RdsClient;
import software.amazon.awssdk.services.rds.model.DBInstance;
import software.amazon.awssdk.services.rds.model.DescribeDbInstancesRequest;
import software.amazon.awssdk.services.rds.model.DescribeDbInstancesResponse;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

/**
 * RDS Database Analyzer Service
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class RDSAnalyzerService {

    private final AwsClientFactory awsClientFactory;

    @Value("${aws.analysis.lookback-days:30}")
    private Integer lookbackDays;

    @Value("${aws.region:us-east-1}")
    private String awsRegion;

    public List<Resource> analyzeAllInstances(String profile, String region) {
        log.info("Starting RDS instance analysis with profile: {}, region: {}", profile, region);

        try {
            RdsClient rdsClient = awsClientFactory.getRdsClient(profile, region);
            CloudWatchClient cloudWatchClient = awsClientFactory.getCloudWatchClient(profile, region);

            DescribeDbInstancesResponse response = rdsClient.describeDBInstances();
            List<Resource> resources = new ArrayList<>();

            for (DBInstance dbInstance : response.dbInstances()) {
                Resource resource = analyzeInstance(dbInstance, cloudWatchClient, region);
                resources.add(resource);
            }

            log.info("Analyzed {} RDS instances in profile: {}, region: {}", resources.size(), profile, region);
            return resources;

        } catch (Exception e) {
            log.error("Error analyzing RDS instances with profile: {}, region: {}: {}", profile, region, e.getMessage(), e);
            return Collections.emptyList();
        }
    }

    private Resource analyzeInstance(DBInstance dbInstance, CloudWatchClient cloudWatchClient, String region) {
        log.debug("Analyzing RDS instance: {}", dbInstance.dbInstanceIdentifier());

        Map<String, Double> metrics = getCloudWatchMetrics(dbInstance.dbInstanceIdentifier(), cloudWatchClient);

        Double monthlyCost = estimateMonthlyCost(dbInstance.dbInstanceClass());

        return Resource.builder()
                .resourceId(dbInstance.dbInstanceIdentifier())
                .resourceArn(dbInstance.dbInstanceArn())
                .resourceType(Resource.ResourceType.RDS_INSTANCE)
                .name(dbInstance.dbInstanceIdentifier())
                .region(region)
                .state(convertDBInstanceState(dbInstance.dbInstanceStatus()))
                .instanceType(dbInstance.dbInstanceClass())
                .cpuUtilization(metrics.get("CPUUtilization"))
                .storageUsed(metrics.get("FreeStorageSpace"))
                .storageTotal(dbInstance.allocatedStorage().doubleValue())
                .monthlyCost(monthlyCost)
                .annualCost(monthlyCost * 12)
                .createdAt(LocalDateTime.ofInstant(dbInstance.instanceCreateTime(), ZoneId.systemDefault()))
                .analyzedAt(LocalDateTime.now())
                .isUnderutilized(metrics.get("DatabaseConnections") < 5.0)
                .build();
    }

    private Map<String, Double> getCloudWatchMetrics(String dbInstanceId, CloudWatchClient cloudWatchClient) {
        Map<String, Double> metrics = new HashMap<>();
        Instant endTime = Instant.now();
        Instant startTime = endTime.minus(lookbackDays, ChronoUnit.DAYS);

        try {
            metrics.put("CPUUtilization", getMetricAverage("CPUUtilization", dbInstanceId, startTime, endTime, cloudWatchClient));
            metrics.put("DatabaseConnections", getMetricAverage("DatabaseConnections", dbInstanceId, startTime, endTime, cloudWatchClient));
            metrics.put("FreeStorageSpace", getMetricAverage("FreeStorageSpace", dbInstanceId, startTime, endTime, cloudWatchClient));
        } catch (Exception e) {
            log.warn("Error fetching CloudWatch metrics for RDS {}: {}", dbInstanceId, e.getMessage());
            metrics.put("CPUUtilization", 0.0);
            metrics.put("DatabaseConnections", 0.0);
            metrics.put("FreeStorageSpace", 0.0);
        }

        return metrics;
    }

    private Double getMetricAverage(String metricName, String dbInstanceId, Instant startTime, Instant endTime, CloudWatchClient cloudWatchClient) {
        try {
            GetMetricStatisticsRequest request = GetMetricStatisticsRequest.builder()
                    .namespace("AWS/RDS")
                    .metricName(metricName)
                    .dimensions(Dimension.builder()
                            .name("DBInstanceIdentifier")
                            .value(dbInstanceId)
                            .build())
                    .startTime(startTime)
                    .endTime(endTime)
                    .period(3600)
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
            log.debug("Could not fetch RDS metric {}: {}", metricName, e.getMessage());
        }

        return 0.0;
    }

    private Resource.ResourceState convertDBInstanceState(String state) {
        return switch (state.toLowerCase()) {
            case "available" -> Resource.ResourceState.AVAILABLE;
            case "stopped" -> Resource.ResourceState.STOPPED;
            case "starting", "stopping", "rebooting" -> Resource.ResourceState.PENDING;
            default -> Resource.ResourceState.UNKNOWN;
        };
    }

    private Double estimateMonthlyCost(String instanceClass) {
        Map<String, Double> hourlyPrices = Map.of(
                "db.t3.micro", 0.017,
                "db.t3.small", 0.034,
                "db.t3.medium", 0.068,
                "db.t3.large", 0.136,
                "db.m5.large", 0.192,
                "db.m5.xlarge", 0.384,
                "db.r5.large", 0.29,
                "db.r5.xlarge", 0.58
        );

        double hourlyPrice = hourlyPrices.getOrDefault(instanceClass, 0.15);
        return hourlyPrice * 730;
    }
}
