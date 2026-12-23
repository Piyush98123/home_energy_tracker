package com.device.ingestion_service.simulation;

import com.device.ingestion_service.config.EnergyUsageClient;
import com.device.ingestion_service.dto.EnergyUsageDto;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Random;

@Component
@Slf4j
public class ContinuousDataSimulation implements CommandLineRunner {

    public static final int requestsPerInterval = 10;

    private final EnergyUsageClient energyUsageClient;

    private final Random random = new Random();

    public ContinuousDataSimulation(EnergyUsageClient energyUsageClient) {
        this.energyUsageClient = energyUsageClient;
    }

    @Override
    public void run(String... args) throws Exception {
        log.info("Starting continuous data simulation...");
    }

    @Scheduled(fixedDelayString = "${simulation.interval}") // Send mock data every 5 seconds
    public void sendMockData(){
        for(int i=0; i< requestsPerInterval; i++){
            EnergyUsageDto mockData = generateMockData();
            log.info("Sending mock data: {}", mockData);
            try{
                energyUsageClient.sendEnergyUsage(mockData);
            } catch (Exception e){
                log.error("Error sending mock data: {}", e.getMessage());
            }
        }
    }

    private EnergyUsageDto generateMockData() {
        EnergyUsageDto mockData =  EnergyUsageDto.builder()
                .deviceId(random.nextLong(1,200))
                .timestamp(Instant.now())
                .energyUsage(Math.round(random.nextDouble(0.0, 2.0)*100.0)/100.0)
                .build();
        return mockData;
    }

}
