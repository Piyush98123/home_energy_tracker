package com.device.ingestion_service.kafka;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.Instant;

public record EnergyUsageEvent(
        Long deviceId,
        @JsonFormat(shape = JsonFormat.Shape.STRING) Instant timestamp, double energyUsage) {
}
