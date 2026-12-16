package com.device.ingestion_service.service;

import com.device.ingestion_service.dto.EnergyUsageDto;
import com.device.ingestion_service.kafka.EnergyUsageEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

@Service
@Slf4j
public class IngestionService {


    @Autowired
    private final KafkaTemplate<String, EnergyUsageEvent> kafkaTemplate;

    public IngestionService(KafkaTemplate<String, EnergyUsageEvent> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    public void ingestData(EnergyUsageDto energyUsageDto) {
        EnergyUsageEvent energyUsageEvent = new EnergyUsageEvent(
                energyUsageDto.deviceId(),
                energyUsageDto.timestamp(),
                energyUsageDto.energyUsage()
        );

        kafkaTemplate.send("energy-usage-topic", energyUsageEvent);
        log.info("Sent energy usage event to Kafka: {}", energyUsageEvent);
    }
}
