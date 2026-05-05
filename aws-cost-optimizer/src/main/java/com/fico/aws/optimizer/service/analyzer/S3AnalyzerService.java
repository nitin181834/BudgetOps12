package com.fico.aws.optimizer.service.analyzer;

import com.fico.aws.optimizer.model.Resource;
import com.fico.aws.optimizer.service.AwsClientFactory;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.*;

import java.time.LocalDateTime;
import java.util.*;

@Service
@Slf4j
@RequiredArgsConstructor
public class S3AnalyzerService {

    private final AwsClientFactory awsClientFactory;

    @Value("${aws.region:us-east-1}")
    private String awsRegion;

    public List<Resource> analyzeAllBuckets(String profile, String region) {
        log.info("Starting S3 bucket analysis with profile: {}, region: {}", profile, region);

        try {
            S3Client s3Client = awsClientFactory.getS3Client(profile, region);

            ListBucketsResponse response = s3Client.listBuckets();
            List<Resource> resources = new ArrayList<>();

            for (Bucket bucket : response.buckets()) {
                resources.add(analyzeBucket(bucket, region));
            }

            log.info("Analyzed {} S3 buckets in profile: {}, region: {}", resources.size(), profile, region);
            return resources;

        } catch (Exception e) {
            log.error("Error analyzing S3 buckets with profile: {}, region: {}: {}", profile, region, e.getMessage(), e);
            return Collections.emptyList();
        }
    }

    private Resource analyzeBucket(Bucket bucket, String region) {
        Double storageGB = estimateBucketSize(bucket.name());
        Double monthlyCost = storageGB * 0.023; // S3 Standard pricing

        return Resource.builder()
                .resourceId(bucket.name())
                .resourceArn(String.format("arn:aws:s3:::%s", bucket.name()))
                .resourceType(Resource.ResourceType.S3_BUCKET)
                .name(bucket.name())
                .region(region)
                .state(Resource.ResourceState.AVAILABLE)
                .storageUsed(storageGB)
                .monthlyCost(monthlyCost)
                .annualCost(monthlyCost * 12)
                .createdAt(LocalDateTime.ofInstant(bucket.creationDate(), java.time.ZoneId.systemDefault()))
                .analyzedAt(LocalDateTime.now())
                .build();
    }

    private Double estimateBucketSize(String bucketName) {
        try {
            // In production, would use CloudWatch GetBucketSize metric
            // For demo, returning mock data
            return Math.random() * 1000; // Random size 0-1000 GB
        } catch (Exception e) {
            return 100.0; // Default
        }
    }
}
