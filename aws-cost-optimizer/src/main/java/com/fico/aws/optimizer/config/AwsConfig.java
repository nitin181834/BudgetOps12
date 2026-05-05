package com.fico.aws.optimizer.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.cloudwatch.CloudWatchClient;
import software.amazon.awssdk.services.costexplorer.CostExplorerClient;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.ec2.Ec2Client;
import software.amazon.awssdk.services.rds.RdsClient;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.sts.StsClient;
import software.amazon.awssdk.services.sts.model.GetCallerIdentityRequest;
import software.amazon.awssdk.services.sts.model.GetCallerIdentityResponse;

import jakarta.annotation.PostConstruct;

/**
 * AWS SDK Configuration
 *
 * Configures AWS SDK v2 clients with credential chain:
 * 1. Environment variables (AWS_ACCESS_KEY_ID, AWS_SECRET_ACCESS_KEY)
 * 2. System properties
 * 3. AWS credentials file (~/.aws/credentials)
 * 4. EC2 instance profile credentials
 * 5. ECS container credentials
 */
@Configuration
@Slf4j
public class AwsConfig {

    @Value("${aws.region:us-east-1}")
    private String awsRegion;

    @PostConstruct
    public void init() {
        log.info("Initializing AWS SDK with region: {}", awsRegion);
        verifyAwsCredentials();
    }

    /**
     * Verify AWS credentials are configured correctly
     */
    private void verifyAwsCredentials() {
        try {
            StsClient stsClient = StsClient.builder()
                    .region(Region.of(awsRegion))
                    .credentialsProvider(DefaultCredentialsProvider.create())
                    .build();

            GetCallerIdentityResponse response = stsClient.getCallerIdentity(
                    GetCallerIdentityRequest.builder().build()
            );

            log.info("✓ AWS credentials verified successfully");
            log.info("  Account: {}", response.account());
            log.info("  ARN: {}", response.arn());
            log.info("  UserId: {}", response.userId());

            stsClient.close();
        } catch (Exception e) {
            log.warn("⚠ AWS credentials not configured or invalid: {}", e.getMessage());
            log.warn("  The application will work in demo mode with limited functionality.");
            log.warn("  To enable full AWS integration, configure credentials:");
            log.warn("  1. Set environment variables: AWS_ACCESS_KEY_ID, AWS_SECRET_ACCESS_KEY");
            log.warn("  2. Configure ~/.aws/credentials file");
            log.warn("  3. Use EC2 instance profile or ECS task role");
        }
    }

    @Bean
    public Ec2Client ec2Client() {
        return Ec2Client.builder()
                .region(Region.of(awsRegion))
                .credentialsProvider(DefaultCredentialsProvider.create())
                .build();
    }

    @Bean
    public RdsClient rdsClient() {
        return RdsClient.builder()
                .region(Region.of(awsRegion))
                .credentialsProvider(DefaultCredentialsProvider.create())
                .build();
    }

    @Bean
    public S3Client s3Client() {
        return S3Client.builder()
                .region(Region.of(awsRegion))
                .credentialsProvider(DefaultCredentialsProvider.create())
                .build();
    }

    @Bean
    public DynamoDbClient dynamoDbClient() {
        return DynamoDbClient.builder()
                .region(Region.of(awsRegion))
                .credentialsProvider(DefaultCredentialsProvider.create())
                .build();
    }

    @Bean
    public CloudWatchClient cloudWatchClient() {
        return CloudWatchClient.builder()
                .region(Region.of(awsRegion))
                .credentialsProvider(DefaultCredentialsProvider.create())
                .build();
    }

    @Bean
    public CostExplorerClient costExplorerClient() {
        return CostExplorerClient.builder()
                .region(Region.US_EAST_1) // Cost Explorer is only available in us-east-1
                .credentialsProvider(DefaultCredentialsProvider.create())
                .build();
    }
}
