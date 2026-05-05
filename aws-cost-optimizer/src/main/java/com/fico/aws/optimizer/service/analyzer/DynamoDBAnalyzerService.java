package com.fico.aws.optimizer.service.analyzer;

import com.fico.aws.optimizer.model.Resource;
import com.fico.aws.optimizer.service.AwsClientFactory;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.*;

import java.time.LocalDateTime;
import java.util.*;

@Service
@Slf4j
@RequiredArgsConstructor
public class DynamoDBAnalyzerService {

    private final AwsClientFactory awsClientFactory;

    @Value("${aws.region:us-east-1}")
    private String awsRegion;

    public List<Resource> analyzeAllTables(String profile, String region) {
        log.info("Starting DynamoDB table analysis with profile: {}, region: {}", profile, region);

        try {
            DynamoDbClient dynamoDbClient = awsClientFactory.getDynamoDbClient(profile, region);

            ListTablesResponse response = dynamoDbClient.listTables();
            List<Resource> resources = new ArrayList<>();

            for (String tableName : response.tableNames()) {
                Resource resource = analyzeTable(tableName, dynamoDbClient, region);
                if (resource != null) {
                    resources.add(resource);
                }
            }

            log.info("Analyzed {} DynamoDB tables in profile: {}, region: {}", resources.size(), profile, region);
            return resources;

        } catch (Exception e) {
            log.error("Error analyzing DynamoDB tables with profile: {}, region: {}: {}", profile, region, e.getMessage(), e);
            return Collections.emptyList();
        }
    }

    private Resource analyzeTable(String tableName, DynamoDbClient dynamoDbClient, String region) {
        try {
            DescribeTableResponse response = dynamoDbClient.describeTable(
                    DescribeTableRequest.builder().tableName(tableName).build()
            );

            TableDescription table = response.table();
            Double monthlyCost = estimateDynamoDBCost(table);

            return Resource.builder()
                    .resourceId(tableName)
                    .resourceArn(table.tableArn())
                    .resourceType(Resource.ResourceType.DYNAMODB_TABLE)
                    .name(tableName)
                    .region(region)
                    .state(Resource.ResourceState.AVAILABLE)
                    .storageUsed(table.tableSizeBytes() / 1_073_741_824.0) // Convert to GB
                    .monthlyCost(monthlyCost)
                    .annualCost(monthlyCost * 12)
                    .createdAt(LocalDateTime.ofInstant(table.creationDateTime(), java.time.ZoneId.systemDefault()))
                    .analyzedAt(LocalDateTime.now())
                    .isUnderutilized(table.itemCount() < 1000)
                    .build();

        } catch (Exception e) {
            log.error("Error analyzing DynamoDB table {}: {}", tableName, e.getMessage());
            return null;
        }
    }

    private Double estimateDynamoDBCost(TableDescription table) {
        // Simplified cost calculation
        if (table.billingModeSummary() != null &&
                table.billingModeSummary().billingMode() == BillingMode.PAY_PER_REQUEST) {
            return 10.0; // On-demand pricing estimate
        } else {
            // Provisioned capacity
            Long readCapacity = table.provisionedThroughput().readCapacityUnits();
            Long writeCapacity = table.provisionedThroughput().writeCapacityUnits();
            return (readCapacity * 0.00013 + writeCapacity * 0.00065) * 730;
        }
    }
}
