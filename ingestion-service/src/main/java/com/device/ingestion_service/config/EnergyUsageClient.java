package com.device.ingestion_service.config;

import com.device.ingestion_service.dto.EnergyUsageDto;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.service.annotation.PostExchange;

public interface EnergyUsageClient {

    @PostExchange("/api/v1/ingestion")
    void sendEnergyUsage(@RequestBody EnergyUsageDto dto);

}
