package com.fico.aws.optimizer.controller;

import com.fico.aws.optimizer.model.Resource;
import com.fico.aws.optimizer.service.analyzer.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * Resource Analysis Controller
 *
 * Endpoints for analyzing AWS resources
 */
@RestController
@RequestMapping("/api/resources")
@Tag(name = "Resource Analysis", description = "AWS resource analysis endpoints")
@Slf4j
@RequiredArgsConstructor
@CrossOrigin(origins = "*")
public class ResourceAnalysisController {

    private final EC2AnalyzerService ec2AnalyzerService;
    private final RDSAnalyzerService rdsAnalyzerService;
    private final EBSAnalyzerService ebsAnalyzerService;
    private final S3AnalyzerService s3AnalyzerService;
    private final DynamoDBAnalyzerService dynamoDBAnalyzerService;

    @GetMapping("/analyze")
    @Operation(summary = "Analyze all AWS resources", description = "Performs comprehensive analysis of all AWS resources across EC2, RDS, EBS, S3, and DynamoDB")
    public ResponseEntity<Map<String, Object>> analyzeAllResources(
            @RequestHeader(value = "X-AWS-Profile", required = false, defaultValue = "default") String profile,
            @RequestHeader(value = "X-AWS-Region", required = false, defaultValue = "us-east-1") String region) {
        log.info("Starting comprehensive resource analysis with profile: {}, region: {}", profile, region);

        try {
            // Parallel analysis using CompletableFuture for better performance
            CompletableFuture<List<Resource>> ec2Future = CompletableFuture.supplyAsync(() -> ec2AnalyzerService.analyzeAllInstances(profile, region));
            CompletableFuture<List<Resource>> rdsFuture = CompletableFuture.supplyAsync(() -> rdsAnalyzerService.analyzeAllInstances(profile, region));
            CompletableFuture<List<Resource>> ebsFuture = CompletableFuture.supplyAsync(() -> ebsAnalyzerService.analyzeAllVolumes(profile, region));
            CompletableFuture<List<Resource>> s3Future = CompletableFuture.supplyAsync(() -> s3AnalyzerService.analyzeAllBuckets(profile, region));
            CompletableFuture<List<Resource>> dynamoFuture = CompletableFuture.supplyAsync(() -> dynamoDBAnalyzerService.analyzeAllTables(profile, region));

            // Wait for all analyses to complete
            CompletableFuture.allOf(ec2Future, rdsFuture, ebsFuture, s3Future, dynamoFuture).join();

            List<Resource> allResources = new ArrayList<>();
            allResources.addAll(ec2Future.get());
            allResources.addAll(rdsFuture.get());
            allResources.addAll(ebsFuture.get());
            allResources.addAll(s3Future.get());
            allResources.addAll(dynamoFuture.get());

            // Calculate summary statistics
            double totalMonthlyCost = allResources.stream()
                    .mapToDouble(r -> r.getMonthlyCost() != null ? r.getMonthlyCost() : 0.0)
                    .sum();

            long idleResources = allResources.stream()
                    .filter(r -> Boolean.TRUE.equals(r.getIsIdle()))
                    .count();

            long underutilizedResources = allResources.stream()
                    .filter(r -> Boolean.TRUE.equals(r.getIsUnderutilized()))
                    .count();

            long orphanedResources = allResources.stream()
                    .filter(r -> Boolean.TRUE.equals(r.getIsOrphaned()))
                    .count();

            Map<String, Object> response = Map.of(
                    "success", true,
                    "totalResources", allResources.size(),
                    "resources", allResources,
                    "summary", Map.of(
                            "totalMonthlyCost", totalMonthlyCost,
                            "totalAnnualCost", totalMonthlyCost * 12,
                            "idleResources", idleResources,
                            "underutilizedResources", underutilizedResources,
                            "orphanedResources", orphanedResources,
                            "ec2Count", ec2Future.get().size(),
                            "rdsCount", rdsFuture.get().size(),
                            "ebsCount", ebsFuture.get().size(),
                            "s3Count", s3Future.get().size(),
                            "dynamodbCount", dynamoFuture.get().size()
                    )
            );

            return ResponseEntity.ok(response);

        } catch (Exception e) {
            log.error("Error analyzing resources: {}", e.getMessage(), e);
            return ResponseEntity.internalServerError().body(Map.of(
                    "success", false,
                    "error", e.getMessage()
            ));
        }
    }

    @GetMapping("/ec2")
    @Operation(summary = "Analyze EC2 instances", description = "Analyze all EC2 instances for cost optimization opportunities")
    public ResponseEntity<List<Resource>> analyzeEC2(
            @RequestHeader(value = "X-AWS-Profile", required = false, defaultValue = "default") String profile,
            @RequestHeader(value = "X-AWS-Region", required = false, defaultValue = "us-east-1") String region) {
        log.info("Analyzing EC2 instances with profile: {}, region: {}", profile, region);
        return ResponseEntity.ok(ec2AnalyzerService.analyzeAllInstances(profile, region));
    }

    @GetMapping("/rds")
    @Operation(summary = "Analyze RDS instances", description = "Analyze all RDS database instances")
    public ResponseEntity<List<Resource>> analyzeRDS(
            @RequestHeader(value = "X-AWS-Profile", required = false, defaultValue = "default") String profile,
            @RequestHeader(value = "X-AWS-Region", required = false, defaultValue = "us-east-1") String region) {
        log.info("Analyzing RDS instances with profile: {}, region: {}", profile, region);
        return ResponseEntity.ok(rdsAnalyzerService.analyzeAllInstances(profile, region));
    }

    @GetMapping("/ebs")
    @Operation(summary = "Analyze EBS volumes", description = "Analyze all EBS volumes")
    public ResponseEntity<List<Resource>> analyzeEBS(
            @RequestHeader(value = "X-AWS-Profile", required = false, defaultValue = "default") String profile,
            @RequestHeader(value = "X-AWS-Region", required = false, defaultValue = "us-east-1") String region) {
        log.info("Analyzing EBS volumes with profile: {}, region: {}", profile, region);
        return ResponseEntity.ok(ebsAnalyzerService.analyzeAllVolumes(profile, region));
    }

    @GetMapping("/s3")
    @Operation(summary = "Analyze S3 buckets", description = "Analyze all S3 buckets")
    public ResponseEntity<List<Resource>> analyzeS3(
            @RequestHeader(value = "X-AWS-Profile", required = false, defaultValue = "default") String profile,
            @RequestHeader(value = "X-AWS-Region", required = false, defaultValue = "us-east-1") String region) {
        log.info("Analyzing S3 buckets with profile: {}, region: {}", profile, region);
        return ResponseEntity.ok(s3AnalyzerService.analyzeAllBuckets(profile, region));
    }

    @GetMapping("/dynamodb")
    @Operation(summary = "Analyze DynamoDB tables", description = "Analyze all DynamoDB tables")
    public ResponseEntity<List<Resource>> analyzeDynamoDB(
            @RequestHeader(value = "X-AWS-Profile", required = false, defaultValue = "default") String profile,
            @RequestHeader(value = "X-AWS-Region", required = false, defaultValue = "us-east-1") String region) {
        log.info("Analyzing DynamoDB tables with profile: {}, region: {}", profile, region);
        return ResponseEntity.ok(dynamoDBAnalyzerService.analyzeAllTables(profile, region));
    }

    @GetMapping("/health")
    @Operation(summary = "Health check", description = "Check if the service is running")
    public ResponseEntity<Map<String, String>> healthCheck() {
        return ResponseEntity.ok(Map.of(
                "status", "UP",
                "service", "AWS Cost Optimizer",
                "version", "1.0.0"
        ));
    }
}
