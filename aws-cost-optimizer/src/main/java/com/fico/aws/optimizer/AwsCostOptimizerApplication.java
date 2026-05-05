package com.fico.aws.optimizer;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * AWS Cost Optimization Engine - Main Application
 *
 * Autonomous engine for analyzing AWS resources, generating cost-saving recommendations,
 * and safely executing optimizations with rollback capabilities.
 *
 * Features:
 * - Real-time AWS resource analysis (EC2, RDS, EBS, S3, DynamoDB)
 * - ML-based recommendation engine with confidence scoring
 * - What-if scenario simulation
 * - Safe execution with automatic snapshots and rollback
 * - REST API with Swagger documentation
 * - WebSocket support for real-time updates
 *
 * @author FICO
 * @version 1.0.0
 */
@SpringBootApplication
@EnableCaching
@EnableAsync
@EnableScheduling
public class AwsCostOptimizerApplication {

    public static void main(String[] args) {
        SpringApplication.run(AwsCostOptimizerApplication.class, args);
        System.out.println("""

            ╔═══════════════════════════════════════════════════════════╗
            ║                                                           ║
            ║     AWS Cost Optimization Engine - STARTED               ║
            ║                                                           ║
            ║     Swagger UI: http://localhost:8080/swagger-ui.html    ║
            ║     H2 Console: http://localhost:8080/h2-console         ║
            ║     API Docs:   http://localhost:8080/api-docs           ║
            ║                                                           ║
            ╚═══════════════════════════════════════════════════════════╝
            """);
    }
}
