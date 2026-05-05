package com.fico.aws.optimizer.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * Swagger/OpenAPI Documentation Configuration
 */
@Configuration
public class SwaggerConfig {

    @Bean
    public OpenAPI customOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("AWS Cost Optimization Engine API")
                        .version("1.0.0")
                        .description("""
                                Autonomous AWS Cost Optimization Engine with ML-based recommendations.

                                ## Features
                                - Real-time AWS resource analysis (EC2, RDS, EBS, S3, DynamoDB)
                                - Intelligent cost-saving recommendations with confidence scores
                                - What-if scenario simulation
                                - Safe execution with automatic snapshots and rollback
                                - Historical optimization tracking

                                ## Authentication
                                AWS credentials are required for actual AWS operations. Configure via:
                                - Environment variables (AWS_ACCESS_KEY_ID, AWS_SECRET_ACCESS_KEY)
                                - AWS credentials file (~/.aws/credentials)
                                - EC2 instance profile or ECS task role
                                """)
                        .contact(new Contact()
                                .name("FICO DevOps Team")
                                .email("devops@fico.com")
                                .url("https://www.fico.com"))
                        .license(new License()
                                .name("Proprietary")
                                .url("https://www.fico.com")))
                .servers(List.of(
                        new Server()
                                .url("http://localhost:8080")
                                .description("Development Server"),
                        new Server()
                                .url("https://api.aws-optimizer.fico.com")
                                .description("Production Server")
                ));
    }
}
