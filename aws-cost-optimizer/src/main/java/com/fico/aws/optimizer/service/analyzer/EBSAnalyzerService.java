package com.fico.aws.optimizer.service.analyzer;

import com.fico.aws.optimizer.model.Resource;
import com.fico.aws.optimizer.service.AwsClientFactory;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.services.ec2.Ec2Client;
import software.amazon.awssdk.services.ec2.model.*;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.*;

@Service
@Slf4j
@RequiredArgsConstructor
public class EBSAnalyzerService {

    private final AwsClientFactory awsClientFactory;

    @Value("${aws.region:us-east-1}")
    private String awsRegion;

    public List<Resource> analyzeAllVolumes(String profile, String region) {
        log.info("Starting EBS volume analysis with profile: {}, region: {}", profile, region);

        try {
            Ec2Client ec2Client = awsClientFactory.getEc2Client(profile, region);

            DescribeVolumesResponse response = ec2Client.describeVolumes();
            List<Resource> resources = new ArrayList<>();

            for (Volume volume : response.volumes()) {
                resources.add(analyzeVolume(volume, region));
            }

            log.info("Analyzed {} EBS volumes in profile: {}, region: {}", resources.size(), profile, region);
            return resources;

        } catch (Exception e) {
            log.error("Error analyzing EBS volumes with profile: {}, region: {}: {}", profile, region, e.getMessage(), e);
            return Collections.emptyList();
        }
    }

    private Resource analyzeVolume(Volume volume, String region) {
        Double monthlyCost = calculateEBSCost(volume.volumeType().toString(), volume.size());
        boolean isOrphaned = volume.state() == VolumeState.AVAILABLE;

        return Resource.builder()
                .resourceId(volume.volumeId())
                .resourceArn(String.format("arn:aws:ec2:%s:*:volume/%s", region, volume.volumeId()))
                .resourceType(Resource.ResourceType.EBS_VOLUME)
                .name(getVolumeName(volume))
                .region(region)
                .state(isOrphaned ? Resource.ResourceState.AVAILABLE : Resource.ResourceState.IN_USE)
                .storageTotal(volume.size().doubleValue())
                .monthlyCost(monthlyCost)
                .annualCost(monthlyCost * 12)
                .createdAt(LocalDateTime.ofInstant(volume.createTime(), ZoneId.systemDefault()))
                .analyzedAt(LocalDateTime.now())
                .isOrphaned(isOrphaned)
                .hasNoSnapshots(true) // Would need snapshot check
                .build();
    }

    private String getVolumeName(Volume volume) {
        return volume.tags().stream()
                .filter(tag -> "Name".equals(tag.key()))
                .map(Tag::value)
                .findFirst()
                .orElse("Unnamed Volume");
    }

    private Double calculateEBSCost(String volumeType, Integer sizeGB) {
        Map<String, Double> pricesPerGB = Map.of(
                "gp3", 0.08,
                "gp2", 0.10,
                "io1", 0.125,
                "io2", 0.125,
                "st1", 0.045,
                "sc1", 0.015
        );

        double pricePerGB = pricesPerGB.getOrDefault(volumeType, 0.10);
        return sizeGB * pricePerGB;
    }
}
