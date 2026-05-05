package com.fico.aws.optimizer.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.auth.credentials.ProfileCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.cloudwatch.CloudWatchClient;
import software.amazon.awssdk.services.costexplorer.CostExplorerClient;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.ec2.Ec2Client;
import software.amazon.awssdk.services.rds.RdsClient;
import software.amazon.awssdk.services.s3.S3Client;

import jakarta.annotation.PreDestroy;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Factory for creating AWS SDK clients based on user-selected profile and region.
 *
 * This component creates AWS clients dynamically per request using the profile
 * selected by the user in the Angular frontend. Clients are cached per (profile, region)
 * combination to avoid creating duplicate connections.
 *
 * Usage:
 * 1. Frontend sends X-AWS-Profile and X-AWS-Region headers with each request
 * 2. Controller extracts these headers and passes to service layer
 * 3. Service calls factory methods to get profile-specific clients
 * 4. Factory reads credentials from ~/.aws/credentials using ProfileCredentialsProvider
 */
@Component
@Slf4j
public class AwsClientFactory {

    // Client caches per (profile:region) combination
    private final Map<String, Ec2Client> ec2ClientCache = new ConcurrentHashMap<>();
    private final Map<String, RdsClient> rdsClientCache = new ConcurrentHashMap<>();
    private final Map<String, S3Client> s3ClientCache = new ConcurrentHashMap<>();
    private final Map<String, DynamoDbClient> dynamoDbClientCache = new ConcurrentHashMap<>();
    private final Map<String, CloudWatchClient> cloudWatchClientCache = new ConcurrentHashMap<>();
    private final Map<String, CostExplorerClient> costExplorerClientCache = new ConcurrentHashMap<>();

    /**
     * Get or create an EC2 client for the specified profile and region.
     *
     * @param profile AWS CLI profile name (e.g., "int_admin", "dev_admin")
     * @param region AWS region (e.g., "us-west-2", "ap-south-1")
     * @return Cached or newly created EC2 client
     */
    public Ec2Client getEc2Client(String profile, String region) {
        String key = buildCacheKey(profile, region);
        return ec2ClientCache.computeIfAbsent(key, k -> {
            log.info("Creating EC2 client for profile: {}, region: {}", profile, region);
            return Ec2Client.builder()
                    .region(Region.of(region))
                    .credentialsProvider(ProfileCredentialsProvider.builder()
                            .profileName(profile)
                            .build())
                    .build();
        });
    }

    /**
     * Get or create an RDS client for the specified profile and region.
     *
     * @param profile AWS CLI profile name
     * @param region AWS region
     * @return Cached or newly created RDS client
     */
    public RdsClient getRdsClient(String profile, String region) {
        String key = buildCacheKey(profile, region);
        return rdsClientCache.computeIfAbsent(key, k -> {
            log.info("Creating RDS client for profile: {}, region: {}", profile, region);
            return RdsClient.builder()
                    .region(Region.of(region))
                    .credentialsProvider(ProfileCredentialsProvider.builder()
                            .profileName(profile)
                            .build())
                    .build();
        });
    }

    /**
     * Get or create an S3 client for the specified profile and region.
     *
     * @param profile AWS CLI profile name
     * @param region AWS region
     * @return Cached or newly created S3 client
     */
    public S3Client getS3Client(String profile, String region) {
        String key = buildCacheKey(profile, region);
        return s3ClientCache.computeIfAbsent(key, k -> {
            log.info("Creating S3 client for profile: {}, region: {}", profile, region);
            return S3Client.builder()
                    .region(Region.of(region))
                    .credentialsProvider(ProfileCredentialsProvider.builder()
                            .profileName(profile)
                            .build())
                    .build();
        });
    }

    /**
     * Get or create a DynamoDB client for the specified profile and region.
     *
     * @param profile AWS CLI profile name
     * @param region AWS region
     * @return Cached or newly created DynamoDB client
     */
    public DynamoDbClient getDynamoDbClient(String profile, String region) {
        String key = buildCacheKey(profile, region);
        return dynamoDbClientCache.computeIfAbsent(key, k -> {
            log.info("Creating DynamoDB client for profile: {}, region: {}", profile, region);
            return DynamoDbClient.builder()
                    .region(Region.of(region))
                    .credentialsProvider(ProfileCredentialsProvider.builder()
                            .profileName(profile)
                            .build())
                    .build();
        });
    }

    /**
     * Get or create a CloudWatch client for the specified profile and region.
     *
     * @param profile AWS CLI profile name
     * @param region AWS region
     * @return Cached or newly created CloudWatch client
     */
    public CloudWatchClient getCloudWatchClient(String profile, String region) {
        String key = buildCacheKey(profile, region);
        return cloudWatchClientCache.computeIfAbsent(key, k -> {
            log.info("Creating CloudWatch client for profile: {}, region: {}", profile, region);
            return CloudWatchClient.builder()
                    .region(Region.of(region))
                    .credentialsProvider(ProfileCredentialsProvider.builder()
                            .profileName(profile)
                            .build())
                    .build();
        });
    }

    /**
     * Get or create a Cost Explorer client for the specified profile.
     * Note: Cost Explorer is always us-east-1 region.
     *
     * @param profile AWS CLI profile name
     * @param region AWS region (ignored for Cost Explorer, always uses us-east-1)
     * @return Cached or newly created Cost Explorer client
     */
    public CostExplorerClient getCostExplorerClient(String profile, String region) {
        // Cost Explorer API is only available in us-east-1
        String key = buildCacheKey(profile, "us-east-1");
        return costExplorerClientCache.computeIfAbsent(key, k -> {
            log.info("Creating Cost Explorer client for profile: {} (region forced to us-east-1)", profile);
            return CostExplorerClient.builder()
                    .region(Region.US_EAST_1)
                    .credentialsProvider(ProfileCredentialsProvider.builder()
                            .profileName(profile)
                            .build())
                    .build();
        });
    }

    /**
     * Build cache key from profile and region.
     *
     * @param profile AWS profile name
     * @param region AWS region
     * @return Cache key in format "profile:region"
     */
    private String buildCacheKey(String profile, String region) {
        return profile + ":" + region;
    }

    /**
     * Close all cached AWS clients on application shutdown.
     * This prevents resource leaks and ensures clean shutdown.
     */
    @PreDestroy
    public void cleanup() {
        log.info("Closing all cached AWS clients...");

        ec2ClientCache.values().forEach(client -> {
            try {
                client.close();
            } catch (Exception e) {
                log.warn("Error closing EC2 client", e);
            }
        });

        rdsClientCache.values().forEach(client -> {
            try {
                client.close();
            } catch (Exception e) {
                log.warn("Error closing RDS client", e);
            }
        });

        s3ClientCache.values().forEach(client -> {
            try {
                client.close();
            } catch (Exception e) {
                log.warn("Error closing S3 client", e);
            }
        });

        dynamoDbClientCache.values().forEach(client -> {
            try {
                client.close();
            } catch (Exception e) {
                log.warn("Error closing DynamoDB client", e);
            }
        });

        cloudWatchClientCache.values().forEach(client -> {
            try {
                client.close();
            } catch (Exception e) {
                log.warn("Error closing CloudWatch client", e);
            }
        });

        costExplorerClientCache.values().forEach(client -> {
            try {
                client.close();
            } catch (Exception e) {
                log.warn("Error closing Cost Explorer client", e);
            }
        });

        ec2ClientCache.clear();
        rdsClientCache.clear();
        s3ClientCache.clear();
        dynamoDbClientCache.clear();
        cloudWatchClientCache.clear();
        costExplorerClientCache.clear();

        log.info("All AWS clients closed successfully");
    }
}
